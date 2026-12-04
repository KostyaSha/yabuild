package com.github.kostyasha.yabuild.idea;

import com.google.gson.JsonObject;
import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.module.ModuleWithNameAlreadyExists;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ContentEntry;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.SourceFolder;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.util.PathUtilRt;
import org.jetbrains.jps.model.java.JavaResourceRootType;
import org.jetbrains.jps.model.java.JavaSourceRootProperties;
import org.jetbrains.jps.model.java.JavaSourceRootType;
import org.jetbrains.jps.model.module.JpsModuleSourceRootType;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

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
    private record RegisteredRoot(Content content, JpsModuleSourceRootType<?> type, boolean defaultJavaRoot) {}
    private record TrackedRoot(Kind kind, String contentUrl) {}
    private record LayoutChange(String url, Kind kind) {}
    record Result(int modulesCreated, int added, int removed, int conflicts) {}

    private final Map<Path, String> moduleDirectories;
    private final List<Root> roots;

    private IdeaSourceLayout(Map<Path, String> moduleDirectories, List<Root> roots) {
        this.moduleDirectories = moduleDirectories;
        this.roots = roots;
    }

    static IdeaSourceLayout read(Path directory, JsonObject scopes, JsonObject directories) {
        var modules = new java.util.TreeMap<Path, String>();
        var roots = new ArrayList<Root>();
        var buildRoot = directory.toAbsolutePath().normalize();
        for (var entry : scopes.entrySet()) {
            Path module = moduleDirectory(buildRoot, entry.getKey(), directories);
            if (module == null) continue;
            var moduleScopes = entry.getValue().getAsJsonArray();
            if (moduleScopes.isEmpty()) continue;
            modules.putIfAbsent(module, entry.getKey());
            for (var element : moduleScopes) {
                var scope = element.getAsJsonObject();
                boolean test = scope.get("kind").getAsString().equals("TEST");
                append(roots, module, scope, "java", test ? Kind.TEST : Kind.MAIN);
                append(roots, module, scope, "kotlin", test ? Kind.TEST : Kind.MAIN);
                append(roots, module, scope, "resources", test ? Kind.TEST_RESOURCES : Kind.RESOURCES);
            }
        }
        return new IdeaSourceLayout(modules, List.copyOf(roots));
    }

    static Path moduleDirectory(Path root, String module, JsonObject directories) {
        if (!module.startsWith("//")) return null;
        if (directories != null && directories.has(module)) {
            var directory = Path.of(directories.get(module).getAsString());
            return directory.isAbsolute() ? directory.normalize() : null;
        }
        var directory = root.resolve(module.substring(2)).normalize();
        return directory.startsWith(root) ? directory : null;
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

    boolean owns(Path path) {
        return moduleDirectories.containsKey(path) || roots.stream().anyMatch(root -> path.startsWith(root.directory()));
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
        var sourceSets = new LinkedHashMap<Content, ContentEntry>();
        var registered = new LinkedHashMap<String, List<RegisteredRoot>>();
        var moduleNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        var manager = ModuleManager.getInstance(project);
        for (Module module : manager.getModules()) {
            moduleNames.add(module.getName());
            for (var entry : ModuleRootManager.getInstance(module).getContentEntries()) {
                var owner = new Content(module, entry.getUrl());
                content.putIfAbsent(owner.url(), owner);
                sourceSets.put(owner, entry);
                for (var folder : entry.getSourceFolders()) {
                    registered.computeIfAbsent(folder.getUrl(), ignored -> new ArrayList<>())
                            .add(new RegisteredRoot(owner, folder.getRootType(), defaultJavaRoot(folder)));
                }
            }
        }

        int modulesCreated = 0;
        String projectPath = project.getBasePath();
        var ideaDirectory = projectPath == null ? null : Path.of(projectPath, ".idea");
        for (var moduleEntry : moduleDirectories.entrySet()) {
            if (ideaDirectory == null) break;
            var moduleDirectory = moduleEntry.getKey();
            String moduleUrl = url(moduleDirectory);
            var entry = content.get(moduleUrl);
            if (entry == null) {
                String name = reserveModuleName(moduleNames, moduleEntry.getValue());
                content.put(moduleUrl, addModule(manager, ideaDirectory, name, moduleUrl));
                modulesCreated++;
            } else if (isLegacyModule(entry.module(), ideaDirectory, moduleDirectory)) {
                String oldName = entry.module().getName();
                String name = reserveModuleName(moduleNames, moduleEntry.getValue());
                renameModule(manager, entry.module(), name);
                moduleNames.remove(oldName);
            }
        }

        int detached = detachDetectedSourceSets(sourceSets, desired, content, registered);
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
            var folders = registered.getOrDefault(path, List.of());
            if (target == null || folders.stream().anyMatch(folder -> folder.type() != root.kind().type
                    || !folder.content().equals(target) && (!folder.defaultJavaRoot()
                    || !VfsUtilCore.isEqualOrAncestor(folder.content().url(), target.url())))) {
                conflicts.add(path);
            } else {
                var change = new LayoutChange(path, root.kind());
                // IDEA can detect Java roots under the outer module before YABuild Sync creates the nested module.
                folders.stream().filter(folder -> !folder.content().equals(target))
                        .forEach(folder -> addChange(removals, folder.content(), change));
                if (folders.stream().noneMatch(folder -> folder.content().equals(target))) {
                    addChange(additions, target, change);
                }
            }
        }
        try {
            int removed = detached + applyChanges(removals, tracked, false);
            int added = applyChanges(additions, tracked, true);
            return new Result(modulesCreated, added, removed, conflicts.size());
        } finally {
            var stored = tracked.entrySet().stream()
                    .map(entry -> entry.getValue().kind().name() + "\t" + entry.getValue().contentUrl() + "\t" + entry.getKey())
                    .toList();
            if (!stored.equals(saved == null ? List.of() : saved)) properties.setList(property, stored);
        }
    }

    private static boolean defaultJavaRoot(SourceFolder folder) {
        return folder.getJpsElement().getProperties() instanceof JavaSourceRootProperties source
                && source.getPackagePrefix().isEmpty() && !source.isForGeneratedSources();
    }

    private static int detachDetectedSourceSets(Map<Content, ContentEntry> sourceSets, Map<String, Root> desired,
                                                 Map<String, Content> content,
                                                 Map<String, List<RegisteredRoot>> registered) {
        int removed = 0;
        // Opening a folder can create separate IDEA content entries at src/main and src/test.
        // Their content roots would otherwise take precedence over the imported module's roots.
        for (var sourceSet : sourceSets.entrySet()) {
            var owner = sourceSet.getKey();
            var entry = sourceSet.getValue();
            var folders = entry.getSourceFolders();
            if (folders.length == 0 || !entry.getExcludeFolderUrls().isEmpty() || !entry.getExcludePatterns().isEmpty()) continue;
            boolean matching = Arrays.stream(folders).allMatch(folder -> {
                var root = desired.get(folder.getUrl());
                if (root == null || root.kind().type != folder.getRootType() || !defaultJavaRoot(folder)) return false;
                var target = content.get(url(root.moduleDirectory()));
                String scope = root.kind() == Kind.TEST ? "test" : "main";
                return target != null && !owner.equals(target)
                        && owner.url().equals(url(root.moduleDirectory().resolve("src").resolve(scope)))
                        && registered.get(folder.getUrl()).stream()
                                .allMatch(other -> other.content().equals(owner)
                                        || other.content().equals(target) && other.type() == root.kind().type);
            });
            if (!matching) continue;

            var model = ModuleRootManager.getInstance(owner.module()).getModifiableModel();
            boolean committed = false;
            try {
                var current = Arrays.stream(model.getContentEntries())
                        .filter(candidate -> candidate.getUrl().equals(owner.url())).findFirst().orElse(null);
                if (current == null) continue;
                model.removeContentEntry(current);
                model.commit();
                committed = true;
                content.remove(owner.url(), owner);
                for (var folder : folders) {
                    registered.get(folder.getUrl()).removeIf(old -> old.content().equals(owner));
                }
                removed += folders.length;
            } finally {
                if (!committed) model.dispose();
            }
        }
        return removed;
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

    private static String moduleName(String path) {
        if (path.equals("//")) return "yabuild";
        return PathUtilRt.suggestFileName("yabuild." + path.substring(2).replace('/', '.'), true, false);
    }

    private static String reserveModuleName(Set<String> used, String path) {
        String base = moduleName(path);
        String name = base;
        for (int suffix = 2; !used.add(name); suffix++) name = base + "-" + suffix;
        return name;
    }

    private static boolean isLegacyModule(Module module, Path ideaDirectory, Path directory) {
        String fileName = directory.getFileName() == null ? "sources" : directory.getFileName().toString();
        String prefix = "yabuild-" + fileName + "-";
        String name = module.getName();
        return name.startsWith(prefix) && name.substring(prefix.length()).matches("[0-9a-f]{1,8}")
                && FileUtil.pathsEqual(module.getModuleFilePath(), ideaDirectory.resolve(name + ".iml").toString());
    }

    private static void renameModule(ModuleManager manager, Module module, String name) {
        var model = manager.getModifiableModel();
        boolean committed = false;
        try {
            model.renameModule(module, name);
            model.commit();
            committed = true;
        } catch (ModuleWithNameAlreadyExists e) {
            throw new IllegalStateException(e);
        } finally {
            if (!committed) model.dispose();
        }
    }

    private static Content addModule(ModuleManager manager, Path ideaDirectory, String name, String url) {
        var module = manager.newModule(ideaDirectory.resolve(name + ".iml"), "JAVA_MODULE");
        var model = ModuleRootManager.getInstance(module).getModifiableModel();
        boolean committed = false;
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
