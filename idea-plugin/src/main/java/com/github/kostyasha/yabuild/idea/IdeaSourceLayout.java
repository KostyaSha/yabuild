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
    private record LayoutChange(String url, Kind kind, boolean add) {}
    record Result(int added, int removed, int conflicts) {}

    private final List<Root> roots;

    private IdeaSourceLayout(List<Root> roots) {
        this.roots = roots;
    }

    static IdeaSourceLayout read(Path directory, JsonObject scopes) {
        var roots = new ArrayList<Root>();
        var buildRoot = directory.toAbsolutePath().normalize();
        for (var entry : scopes.entrySet()) {
            if (!entry.getKey().startsWith("//")) continue;
            Path module = buildRoot.resolve(entry.getKey().substring(2)).normalize();
            if (!module.startsWith(buildRoot)) continue;
            for (var element : entry.getValue().getAsJsonArray()) {
                var scope = element.getAsJsonObject();
                boolean test = scope.get("kind").getAsString().equals("TEST");
                append(roots, module, scope, "java", test ? Kind.TEST : Kind.MAIN);
                append(roots, module, scope, "kotlin", test ? Kind.TEST : Kind.MAIN);
                append(roots, module, scope, "resources", test ? Kind.TEST_RESOURCES : Kind.RESOURCES);
            }
        }
        return new IdeaSourceLayout(List.copyOf(roots));
    }

    private static void append(List<Root> roots, Path module, JsonObject scope, String key, Kind kind) {
        for (var value : scope.getAsJsonArray(key)) {
            Path directory = module.resolve(value.getAsString()).normalize();
            if (directory.startsWith(module)) roots.add(new Root(module, directory, kind));
        }
    }

    boolean canApply(Project project, Path directory) {
        return !roots.isEmpty() || PropertiesComponent.getInstance(project).getList(property(directory)) != null;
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
            if (existing != null && existing.kind() != root.kind()) conflicts.add(url);
        }
        conflicts.forEach(desired::remove);

        var properties = PropertiesComponent.getInstance(project);
        String property = property(directory);
        var tracked = new LinkedHashMap<String, Kind>();
        var saved = properties.getList(property);
        if (saved != null) {
            for (String item : saved) {
                int separator = item.indexOf('\t');
                if (separator < 0) continue;
                for (Kind kind : Kind.values()) {
                    if (kind.name().equals(item.substring(0, separator))) {
                        tracked.put(item.substring(separator + 1), kind);
                    }
                }
            }
        }

        var content = new ArrayList<Content>();
        for (Module module : ModuleManager.getInstance(project).getModules()) {
            for (var entry : ModuleRootManager.getInstance(module).getContentEntries()) {
                content.add(new Content(module, entry.getUrl()));
            }
        }

        // A YABuild-only project may have no IDEA module or no content entry for a linked directory.
        desired.values().stream().filter(root -> owner(content, url(root.directory())) == null)
                .map(Root::moduleDirectory).distinct()
                .sorted(Comparator.comparingInt(Path::getNameCount)).forEach(moduleDirectory -> {
                    if (owner(content, url(moduleDirectory)) == null) {
                        var entry = addModule(project, moduleDirectory);
                        if (entry != null) content.add(entry);
                    }
                });

        var changes = new LinkedHashMap<Content, List<LayoutChange>>();
        for (String path : tracked.keySet()) {
            if (!conflicts.contains(path)) {
                var root = desired.get(path);
                if (root == null || root.kind() != tracked.get(path)) {
                    var owner = owner(content, path);
                    if (owner != null) addChange(changes, owner, new LayoutChange(path, tracked.get(path), false));
                }
            }
        }
        for (var entry : desired.entrySet()) {
            String path = entry.getKey();
            var owner = owner(content, path);
            if (owner != null) addChange(changes, owner, new LayoutChange(path, entry.getValue().kind(), true));
            else conflicts.add(path);
        }

        int added = 0;
        int removed = 0;
        for (var entry : changes.entrySet()) {
            var contentRoot = entry.getKey();
            var model = ModuleRootManager.getInstance(contentRoot.module()).getModifiableModel();
            boolean committed = false;
            try {
                for (var target : model.getContentEntries()) {
                    if (!target.getUrl().equals(contentRoot.url())) continue;
                    for (var change : entry.getValue()) {
                        var folder = sourceFolder(target, change.url());
                        if (change.add()) {
                            if (folder == null) {
                                target.addSourceFolder(change.url(), change.kind().type);
                                tracked.put(change.url(), change.kind());
                                added++;
                            } else if (folder.getRootType() != change.kind().type) {
                                conflicts.add(change.url());
                            }
                        } else {
                            if (folder != null && folder.getRootType() == change.kind().type) {
                                target.removeSourceFolder(folder);
                                removed++;
                            }
                            tracked.remove(change.url());
                        }
                    }
                    break;
                }
                if (model.isChanged()) {
                    model.commit();
                    committed = true;
                }
            } finally {
                if (!committed) model.dispose();
            }
        }
        properties.setList(property, tracked.entrySet().stream()
                .map(entry -> entry.getValue().name() + "\t" + entry.getKey()).toList());
        return new Result(added, removed, conflicts.size());
    }

    private static Content owner(List<Content> content, String directory) {
        return content.stream().filter(entry -> directory.equals(entry.url()) || directory.startsWith(entry.url() + "/"))
                .max(Comparator.comparingInt(entry -> entry.url().length())).orElse(null);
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
