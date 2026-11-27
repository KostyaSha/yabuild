package com.github.kostyasha.yabuild.idea;

import com.google.gson.JsonObject;
import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ContentEntry;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vfs.VfsUtilCore;
import org.jetbrains.jps.model.java.JavaResourceRootType;
import org.jetbrains.jps.model.java.JavaSourceRootType;
import org.jetbrains.jps.model.module.JpsModuleSourceRootType;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

final class IdeaSourceLayout {
    private enum Kind {
        MAIN(JavaSourceRootType.SOURCE), TEST(JavaSourceRootType.TEST_SOURCE),
        RESOURCES(JavaResourceRootType.RESOURCE), TEST_RESOURCES(JavaResourceRootType.TEST_RESOURCE);

        final JpsModuleSourceRootType<?> type;

        Kind(JpsModuleSourceRootType<?> type) {
            this.type = type;
        }
    }

    private record Root(Path moduleDirectory, Path directory, Kind kind) {}
    private record Content(Module module, String url) {}
    private record RegisteredRoot(Content content, JpsModuleSourceRootType<?> type) {}
    private record TrackedRoot(Kind kind, String contentUrl) {}
    private record LayoutChange(String url, Kind kind) {}
    record Result(int modulesCreated, int added, int removed, int conflicts) {}

    private final List<Path> moduleDirectories;
    private final List<Root> roots;

    private IdeaSourceLayout(List<Path> moduleDirectories, List<Root> roots) {
        this.moduleDirectories = moduleDirectories;
        this.roots = roots;
    }

    static IdeaSourceLayout read(Path directory, JsonObject scopes) {
        var modules = new ArrayList<Path>();
        var roots = new ArrayList<Root>();
        var buildRoot = directory.toAbsolutePath().normalize();
        for (var entry : scopes.entrySet()) {
            if (!entry.getKey().startsWith("//")) continue;
            Path module = buildRoot.resolve(entry.getKey().substring(2)).normalize();
            if (!module.startsWith(buildRoot)) continue;
            var moduleScopes = entry.getValue().getAsJsonArray();
            if (moduleScopes.isEmpty()) continue;
            modules.add(module);
            for (var element : moduleScopes) {
                var scope = element.getAsJsonObject();
                boolean test = scope.get("kind").getAsString().equals("TEST");
                append(roots, module, scope, "java", test ? Kind.TEST : Kind.MAIN);
                append(roots, module, scope, "kotlin", test ? Kind.TEST : Kind.MAIN);
                append(roots, module, scope, "resources", test ? Kind.TEST_RESOURCES : Kind.RESOURCES);
            }
        }
        return new IdeaSourceLayout(modules.stream().distinct().sorted().toList(), List.copyOf(roots));
    }

    private static void append(List<Root> roots, Path module, JsonObject scope, String key, Kind kind) {
        for (var value : scope.getAsJsonArray(key)) {
            Path directory = module.resolve(value.getAsString()).normalize();
            if (directory.startsWith(module)) roots.add(new Root(module, directory, kind));
        }
    }

    boolean canApply(Project project, Path directory) {
        return !moduleDirectories.isEmpty() || PropertiesComponent.getInstance(project).getList(property(directory)) != null;
    }

    Result apply(Project project, Path directory) {
        return WriteAction.compute(() -> update(project, directory));
    }

    private Result update(Project project, Path directory) {
        var desired = new LinkedHashMap<String, Root>();
        var conflicts = new LinkedHashSet<String>();
        for (var root : roots) {
            String url = url(root.directory());
            Root existing = desired.putIfAbsent(url, root);
            if (existing != null) {
                if (existing.kind() != root.kind()) conflicts.add(url);
                else if (root.moduleDirectory().getNameCount() > existing.moduleDirectory().getNameCount()) {
                    desired.put(url, root);
                }
            }
        }
        conflicts.forEach(desired::remove);

        var properties = PropertiesComponent.getInstance(project);
        String property = property(directory);
        var tracked = new LinkedHashMap<String, TrackedRoot>();
        var saved = properties.getList(property);
        if (saved != null) {
            for (String item : saved) {
                String[] fields = item.split("\t", 3);
                if (fields.length < 2) continue;
                for (Kind kind : Kind.values()) {
                    if (kind.name().equals(fields[0])) {
                        tracked.put(fields[fields.length - 1], new TrackedRoot(kind, fields.length == 3 ? fields[1] : null));
                    }
                }
            }
        }

        var content = new LinkedHashMap<String, Content>();
        var registered = new LinkedHashMap<String, List<RegisteredRoot>>();
        for (Module module : ModuleManager.getInstance(project).getModules()) {
            for (var entry : ModuleRootManager.getInstance(module).getContentEntries()) {
                var owner = new Content(module, entry.getUrl());
                content.putIfAbsent(owner.url(), owner);
                for (var folder : entry.getSourceFolders()) {
                    registered.computeIfAbsent(folder.getUrl(), ignored -> new ArrayList<>())
                            .add(new RegisteredRoot(owner, folder.getRootType()));
                }
            }
        }

        int modulesCreated = 0;
        for (Path moduleDirectory : moduleDirectories) {
            String moduleUrl = url(moduleDirectory);
            if (content.containsKey(moduleUrl)) continue;
            var entry = addModule(project, moduleDirectory);
            if (entry != null) {
                content.put(moduleUrl, entry);
                modulesCreated++;
            }
        }

        var removals = new LinkedHashMap<Content, List<LayoutChange>>();
        var trackedEntries = tracked.entrySet().iterator();
        while (trackedEntries.hasNext()) {
            var trackedEntry = trackedEntries.next();
            String path = trackedEntry.getKey();
            var previous = trackedEntry.getValue();
            var folders = registered.getOrDefault(path, List.of());
            var old = folders.stream().filter(folder -> folder.type() == previous.kind().type)
                    .filter(folder -> previous.contentUrl() == null || previous.contentUrl().equals(folder.content().url()))
                    .max(Comparator.comparingInt(folder -> folder.content().url().length())).orElse(null);
            if (old == null) {
                trackedEntries.remove();
                continue;
            }
            var root = desired.get(path);
            var target = root == null ? null : content.get(url(root.moduleDirectory()));
            trackedEntry.setValue(new TrackedRoot(previous.kind(), old.content().url()));
            if (conflicts.contains(path)) continue;
            if (root != null && (target == null || folders.stream().anyMatch(folder -> !folder.equals(old)
                    && (!folder.content().equals(target) || folder.type() != root.kind().type)))) {
                conflicts.add(path);
                continue;
            }
            if (root == null || previous.kind() != root.kind() || !old.content().equals(target)) {
                addChange(removals, old.content(), new LayoutChange(path, previous.kind()));
                folders.remove(old);
            }
        }
        var additions = new LinkedHashMap<Content, List<LayoutChange>>();
        for (var entry : desired.entrySet()) {
            String path = entry.getKey();
            if (conflicts.contains(path)) continue;
            var root = entry.getValue();
            var target = content.get(url(root.moduleDirectory()));
            if (target == null || registered.getOrDefault(path, List.of()).stream()
                    .anyMatch(folder -> !folder.content().equals(target) || folder.type() != root.kind().type)) {
                conflicts.add(path);
            } else if (registered.getOrDefault(path, List.of()).isEmpty()) {
                addChange(additions, target, new LayoutChange(path, root.kind()));
            }
        }
        try {
            int removed = applyChanges(removals, tracked, false);
            int added = applyChanges(additions, tracked, true);
            return new Result(modulesCreated, added, removed, conflicts.size());
        } finally {
            var stored = tracked.entrySet().stream()
                    .map(entry -> entry.getValue().kind().name() + "\t" + entry.getValue().contentUrl() + "\t" + entry.getKey())
                    .toList();
            if (!stored.equals(saved == null ? List.of() : saved)) properties.setList(property, stored);
        }
    }

    private static int applyChanges(Map<Content, List<LayoutChange>> changes, Map<String, TrackedRoot> tracked, boolean add) {
        int changed = 0;
        for (var entry : changes.entrySet()) {
            var contentRoot = entry.getKey();
            var model = ModuleRootManager.getInstance(contentRoot.module()).getModifiableModel();
            var applied = new ArrayList<LayoutChange>();
            boolean committed = false;
            try {
                for (var target : model.getContentEntries()) {
                    if (!target.getUrl().equals(contentRoot.url())) continue;
                    for (var change : entry.getValue()) {
                        var folder = sourceFolder(target, change.url());
                        if (add) {
                            if (folder == null) {
                                target.addSourceFolder(change.url(), change.kind().type);
                                applied.add(change);
                            }
                        } else if (folder != null && folder.getRootType() == change.kind().type) {
                            target.removeSourceFolder(folder);
                            applied.add(change);
                        }
                    }
                    break;
                }
                if (model.isChanged()) {
                    model.commit();
                    committed = true;
                    for (var change : applied) {
                        if (add) tracked.put(change.url(), new TrackedRoot(change.kind(), contentRoot.url()));
                        else tracked.remove(change.url());
                    }
                    changed += applied.size();
                }
            } finally {
                if (!committed) model.dispose();
            }
        }
        return changed;
    }

    private static com.intellij.openapi.roots.SourceFolder sourceFolder(ContentEntry entry, String url) {
        for (var folder : entry.getSourceFolders()) {
            if (folder.getUrl().equals(url)) return folder;
        }
        return null;
    }

    private static void addChange(Map<Content, List<LayoutChange>> changes, Content owner, LayoutChange change) {
        changes.computeIfAbsent(owner, ignored -> new ArrayList<>()).add(change);
    }

    private static Content addModule(Project project, Path directory) {
        if (project.getBasePath() == null) return null;
        String fileName = directory.getFileName() == null ? "sources" : directory.getFileName().toString();
        String name = "yabuild-" + fileName + "-" + Integer.toUnsignedString(directory.hashCode(), 16);
        var path = Path.of(project.getBasePath(), ".idea", name + ".iml");
        var module = ModuleManager.getInstance(project).newModule(path, "JAVA_MODULE");
        var model = ModuleRootManager.getInstance(module).getModifiableModel();
        boolean committed = false;
        String url = url(directory);
        try {
            model.inheritSdk();
            model.addContentEntry(url);
            model.commit();
            committed = true;
            return new Content(module, url);
        } finally {
            if (!committed) model.dispose();
        }
    }

    private static String url(Path path) { return VfsUtilCore.pathToUrl(FileUtil.toSystemIndependentName(path.toString())); }
    private static String property(Path directory) { return "yabuild.sourceRoots." + directory.toAbsolutePath().normalize(); }
}
