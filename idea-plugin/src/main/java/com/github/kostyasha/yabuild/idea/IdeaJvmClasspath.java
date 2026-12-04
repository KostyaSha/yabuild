package com.github.kostyasha.yabuild.idea;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.intellij.execution.ExecutionException;
import com.intellij.execution.process.CapturingProcessHandler;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.DependencyScope;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.ModifiableRootModel;
import com.intellij.openapi.roots.OrderRootType;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VfsUtilCore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

record IdeaJvmClasspath(Path root, Map<String, List<String>> main, Map<String, List<String>> test) {
    static IdeaJvmClasspath load(Project project, Path directory, ProgressIndicator indicator)
            throws IOException, ExecutionException {
        var root = directory.toAbsolutePath().normalize();
        var response = Files.createTempFile("yabuild-jvm-classpaths-", ".json");
        try {
            var command = BuildProcess.launcher(root, null, false)
                    .withParameters("jvm-classpaths", "--output-file", response.toString());
            var sdkHome = ReadAction.compute(() -> {
                var sdk = ProjectRootManager.getInstance(project).getProjectSdk();
                return sdk == null ? null : sdk.getHomePath();
            });
            if (sdkHome != null) {
                command.setExePath(Path.of(sdkHome, "bin", SystemInfo.isWindows ? "java.exe" : "java").toString());
            }
            var output = new CapturingProcessHandler(command).runProcessWithProgressIndicator(indicator);
            if (output.isCancelled()) throw new ProcessCanceledException();
            if (output.getExitCode() != 0) {
                var details = (output.getStdout() + "\n" + output.getStderr()).strip();
                throw new IOException("YABuild could not resolve JVM classpaths\n"
                        + details.substring(Math.max(0, details.length() - 4000)));
            }
            var model = JsonParser.parseString(Files.readString(response)).getAsJsonObject();
            var directories = model.getAsJsonObject("moduleDirectories");
            return new IdeaJvmClasspath(root, readLibraries(root, model.getAsJsonObject("main"), directories),
                    readLibraries(root, model.getAsJsonObject("test"), directories));
        } finally {
            Files.deleteIfExists(response);
        }
    }

    private static Map<String, List<String>> readLibraries(Path root, JsonObject model, JsonObject directories) {
        var libraries = new LinkedHashMap<String, List<String>>();
        for (var entry : model.entrySet()) {
            var module = IdeaSourceLayout.moduleDirectory(root, entry.getKey(), directories);
            if (module == null) continue;
            var urls = entry.getValue().getAsJsonArray().asList().stream()
                    .map(value -> Path.of(value.getAsString())).filter(Files::exists)
                    // This sync can create the dependency JAR before IDEA's next VFS refresh.
                    .filter(path -> LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path) != null)
                    .map(VfsUtil::getUrlForLibraryRoot).distinct().toList();
            libraries.put(VfsUtilCore.pathToUrl(FileUtil.toSystemIndependentName(module.toString())), urls);
        }
        return Map.copyOf(libraries);
    }

    void apply(Project project) {
        WriteAction.run(() -> {
            for (var module : ModuleManager.getInstance(project).getModules()) {
                var manager = ModuleRootManager.getInstance(module);
                var model = manager.getModifiableModel();
                boolean committed = false;
                try {
                    updateLibrary(model, manager, "main", main, DependencyScope.COMPILE);
                    updateLibrary(model, manager, "test", test, DependencyScope.TEST);
                    if (model.isChanged()) {
                        model.commit();
                        committed = true;
                    }
                } finally {
                    if (!committed) model.dispose();
                }
            }
        });
    }

    private void updateLibrary(ModifiableRootModel model, ModuleRootManager manager, String kind,
                               Map<String, List<String>> libraries, DependencyScope scope) {
        String name = "YABuild " + kind + " classpath [" + root + "]";
        var urls = Arrays.stream(manager.getContentEntries())
                .flatMap(content -> libraries.getOrDefault(content.getUrl(), List.of()).stream()).distinct().toList();
        var table = model.getModuleLibraryTable();
        var library = table.getLibraryByName(name);
        if (urls.isEmpty()) {
            if (library != null) table.removeLibrary(library);
            return;
        }
        if (library == null) library = table.createLibrary(name);
        var current = List.of(library.getUrls(OrderRootType.CLASSES));
        if (!current.equals(urls)) {
            var writable = library.getModifiableModel();
            current.forEach(url -> writable.removeRoot(url, OrderRootType.CLASSES));
            urls.forEach(url -> writable.addRoot(url, OrderRootType.CLASSES));
            writable.commit();
        }
        var orderEntry = model.findLibraryOrderEntry(library);
        if (orderEntry != null && orderEntry.getScope() != scope) orderEntry.setScope(scope);
    }
}
