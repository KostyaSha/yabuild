package com.github.kostyasha.yabuild.idea;

import com.google.gson.JsonObject;
import com.intellij.build.events.impl.FailureResultImpl;
import com.intellij.build.events.impl.SkippedResultImpl;
import com.intellij.build.events.impl.SuccessResultImpl;
import com.intellij.build.progress.BuildProgress;
import com.intellij.execution.process.ProcessOutputType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** JUnit node IDs are local to the test task. */
final class BuildTestTree {
    private final BuildProgress<?> task;
    private final Map<String, Node> active = new LinkedHashMap<>();
    private boolean failed;

    BuildTestTree(BuildProgress<?> task) {
        this.task = task;
    }

    void event(String kind, JsonObject record) {
        String id = record.get("id").getAsString();
        if ("STARTED".equals(kind)) {
            var parent = record.has("parentId") ? active.get(record.get("parentId").getAsString()) : null;
            var progress = (parent == null ? task : parent.progress).startChildProgress(record.get("name").getAsString());
            active.put(id, new Node(progress, parent));
            return;
        }
        var node = active.get(id);
        if (node == null) return;
        switch (kind) {
            case "OUTPUT" -> node.progress.output(record.get("text").getAsString(),
                    record.get("stderr").getAsBoolean() ? ProcessOutputType.STDERR : ProcessOutputType.STDOUT);
            case "FAILED" -> {
                failed = true;
                for (var ancestor = node; ancestor != null; ancestor = ancestor.parent) {
                    ancestor.failed = true;
                }
                String text = record.has("details") ? record.get("details").getAsString() : "";
                node.progress.output(text.isBlank() ? record.get("text").getAsString() + "\n" : text,
                        ProcessOutputType.STDERR);
            }
            case "SKIPPED" -> {
                node.skipped = true;
                node.progress.output(record.get("text").getAsString() + "\n", ProcessOutputType.SYSTEM);
            }
            case "FINISHED" -> {
                active.remove(id);
                if (node.failed) node.progress.finish(new FailureResultImpl());
                else if (node.skipped) node.progress.finish(new SkippedResultImpl());
                else node.progress.finish(new SuccessResultImpl());
            }
        }
    }

    void finish(JsonObject record) {
        if (record.has("text") && (!failed || !active.isEmpty())) {
            var launcher = task.startChildProgress("JUnit launcher");
            launcher.output(record.get("text").getAsString() + "\n", ProcessOutputType.STDERR);
            launcher.finish(new FailureResultImpl());
        }
        cancel();
    }

    void cancel() {
        // Finish children before their parents when a test process exits early.
        var unfinished = new ArrayList<>(active.values());
        Collections.reverse(unfinished);
        for (var node : unfinished) node.progress.cancel();
        active.clear();
    }

    private static final class Node {
        final BuildProgress<?> progress;
        final Node parent;
        boolean failed;
        boolean skipped;

        Node(BuildProgress<?> progress, Node parent) {
            this.progress = progress;
            this.parent = parent;
        }
    }
}
