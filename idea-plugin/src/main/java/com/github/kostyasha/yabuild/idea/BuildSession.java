package com.github.kostyasha.yabuild.idea;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.intellij.build.DefaultBuildDescriptor;
import com.intellij.build.BuildViewManager;
import com.intellij.build.FilePosition;
import com.intellij.build.events.MessageEvent;
import com.intellij.build.progress.BuildProgress;
import com.intellij.build.progress.BuildProgressDescriptor;
import com.intellij.build.progress.BuildProgressDescriptorImpl;
import com.intellij.execution.process.ProcessOutputType;
import com.intellij.openapi.project.Project;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class BuildSession {
    record Declaration(String task, Path file, int line) {}

    final List<Declaration> declarations = new ArrayList<>();
    private final BuildProgress<BuildProgressDescriptor> root;
    private final Path directory;
    private final Map<String, BuildProgress<?>> active = new HashMap<>();
    private boolean header;
    private List<String> paths;

    BuildSession(Project project, Path directory, String title, boolean loading) {
        this.directory = directory;
        var descriptor = new DefaultBuildDescriptor(new Object(), title, directory.toString(), System.currentTimeMillis());
        descriptor.setActivateToolWindowWhenAdded(!loading);
        descriptor.setActivateToolWindowWhenFailed(true);
        root = BuildViewManager.createBuildProgress(project).start(new BuildProgressDescriptorImpl(descriptor));
    }

    void event(String line) throws IOException {
        JsonObject record = JsonParser.parseString(line).getAsJsonObject();
        String type = record.get("type").getAsString();
        if (!header) {
            if (!type.equals("protocol") || record.get("version").getAsInt() != 1) {
                throw new IOException("Unsupported YABuild event protocol");
            }
            header = true;
            return;
        }
        JsonElement task = record.get("task");
        String path = task == null || task.isJsonNull() ? null : task.getAsString();
        switch (type) {
            case "tasks" -> {
                paths = new ArrayList<>();
                JsonObject locations = record.getAsJsonObject("declarations");
                declarations.clear();
                for (JsonElement item : record.getAsJsonArray("paths")) {
                    String name = item.getAsString();
                    paths.add(name);
                    if (locations != null && locations.has(name)) {
                        var source = locations.getAsJsonObject(name);
                        declarations.add(new Declaration(name, directory.resolve(source.get("file").getAsString()).normalize(),
                                source.get("line").getAsInt()));
                    }
                }
            }
            case "message" -> {
                var node = path == null ? root : task(path);
                showMessage(node, directory, record);
            }
            case "progress" -> task(path).progress(path + "  " + record.get("detail").getAsString());
            case "inputPrepared" -> task(path).output("Prepared input '" + record.get("field").getAsString() + "'\n",
                    ProcessOutputType.STDOUT);
            case "finished" -> {
                var node = task(path);
                String result = record.get("result").getAsString();
                String title = path + "  " + result;
                long now = System.currentTimeMillis();
                switch (result) {
                    case "SUCCESS", "UPTODATE" -> node.finish(now, result.equals("UPTODATE"), title);
                    case "FAIL" -> node.fail(now, title);
                    default -> throw new IOException("Unknown task result: " + result);
                }
                active.remove(path);
            }
        }
    }

    static void showMessage(BuildProgress<?> node, Path directory, JsonObject record) {
        String text = record.get("text").getAsString();
        node.output(text + "\n", ProcessOutputType.STDOUT);
        JsonObject declaration = record.getAsJsonObject("declaration");
        if (declaration != null) {
            Path file = directory.resolve(declaration.get("file").getAsString()).normalize();
            int line = declaration.get("line").getAsInt();
            node.fileMessage(text, text, MessageEvent.Kind.ERROR, new FilePosition(file, line - 1, 0));
        }
    }

    private BuildProgress<?> task(String path) throws IOException {
        if (path == null) throw new IOException("Missing task path in YABuild event");
        return active.computeIfAbsent(path, root::startChildProgress);
    }

    void output(String text, ProcessOutputType stream) {
        root.output(text, stream);
    }

    List<String> complete(boolean loading) throws IOException {
        if (!header || (loading && paths == null) || !active.isEmpty()) {
            throw new IOException("Incomplete YABuild event stream");
        }
        root.finish();
        return paths;
    }

    void abort(String error) {
        active.forEach((path, node) -> node.cancel(System.currentTimeMillis(), path));
        if (error == null) {
            root.cancel();
        } else {
            root.output(error + "\n", ProcessOutputType.STDERR);
            root.fail(System.currentTimeMillis(), error);
        }
    }
}
