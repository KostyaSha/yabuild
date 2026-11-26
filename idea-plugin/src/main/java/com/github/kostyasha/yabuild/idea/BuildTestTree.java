package com.github.kostyasha.yabuild.idea;

import com.google.gson.JsonObject;
import com.intellij.build.events.EventResult;
import com.intellij.build.events.Failure;
import com.intellij.build.events.FailureResult;
import com.intellij.build.events.SkippedResult;
import com.intellij.build.events.SuccessResult;
import com.intellij.build.events.Warning;
import com.intellij.build.events.impl.FailureResultImpl;
import com.intellij.build.events.impl.SkippedResultImpl;
import com.intellij.build.events.impl.SuccessResultImpl;
import com.intellij.build.progress.BuildProgress;
import com.intellij.execution.process.ProcessOutputType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** JUnit node IDs are local to the test task. */
final class BuildTestTree {
    private final BuildProgress<?> task;
    private final String taskPath;
    private final Map<String, Node> active = new LinkedHashMap<>();
    private boolean failed;

    BuildTestTree(BuildProgress<?> task, String taskPath) {
        this.task = task;
        this.taskPath = taskPath;
    }

    void event(String kind, JsonObject record) {
        String id = record.get("id").getAsString();
        if ("STARTED".equals(kind)) {
            var parent = record.has("parentId") ? active.get(record.get("parentId").getAsString()) : null;
            String name = record.get("name").getAsString();
            var progress = (parent == null ? task : parent.progress).startChildProgress(name);
            var selection = record.has("selector") ? new Selection(taskPath, record.get("selector").getAsString(), name) : null;
            active.put(id, new Node(progress, parent, selection));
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
                node.progress.finish(node.result());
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
        final Selection selection;
        boolean failed;
        boolean skipped;

        Node(BuildProgress<?> progress, Node parent, Selection selection) {
            this.progress = progress;
            this.parent = parent;
            this.selection = selection;
        }

        EventResult result() {
            if (failed) return selection == null ? new FailureResultImpl() : new Failed(selection);
            if (skipped) return selection == null ? new SkippedResultImpl() : new Skipped(selection);
            return selection == null ? new SuccessResultImpl() : new Passed(selection);
        }
    }

    record Selection(String task, String id, String name) {}

    // Build supplies the finished result to context actions, even when names are duplicated.
    interface SelectableResult extends EventResult {
        Selection selection();
    }

    private record Failed(Selection selection) implements FailureResult, SelectableResult {
        @Override public List<? extends Failure> getFailures() { return List.of(); }
    }

    private record Skipped(Selection selection) implements SkippedResult, SelectableResult {}

    private record Passed(Selection selection) implements SuccessResult, SelectableResult {
        @Override public boolean isUpToDate() { return false; }
        @Override public List<? extends Warning> getWarnings() { return List.of(); }
    }
}
