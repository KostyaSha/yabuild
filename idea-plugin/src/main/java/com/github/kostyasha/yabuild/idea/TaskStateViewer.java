package com.github.kostyasha.yabuild.idea;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.intellij.execution.ExecutionException;
import com.intellij.execution.process.CapturingProcessHandler;
import com.intellij.execution.process.ProcessOutput;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;
import com.intellij.ui.components.JBTabbedPane;
import org.jetbrains.annotations.NotNull;

import javax.swing.Action;
import javax.swing.JComponent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;

final class TaskStateViewer extends DialogWrapper {
    private record Snapshot(boolean saved, JsonElement inputs, JsonElement inputTypes, JsonElement taskProducts,
                            JsonElement output) {}

    private final Snapshot snapshot;

    private TaskStateViewer(Project project, String task, Snapshot snapshot) {
        super(project);
        this.snapshot = snapshot;
        setTitle("Saved State · " + task);
        setCancelButtonText("Close");
        init();
    }

    static void open(Project project, Path root, String task, BooleanSupplier disposed, Runnable finished) {
        new Task.Backgroundable(project, "Reading YABuild task state", true) {
            private Snapshot snapshot;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    snapshot = read(root, task, indicator);
                } catch (IOException | ExecutionException e) {
                    throw new IllegalStateException(e.getMessage(), e);
                }
            }

            @Override
            public void onSuccess() {
                if (disposed.getAsBoolean() || project.isDisposed()) return;
                if (snapshot.saved()) {
                    new TaskStateViewer(project, task, snapshot).show();
                } else {
                    Messages.showInfoMessage(project, "No saved state for " + task + ". Run the task to create a snapshot.",
                            "YABuild Saved State");
                }
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                if (!disposed.getAsBoolean() && !project.isDisposed()) {
                    Messages.showErrorDialog(project, error.getMessage(), "Could Not Read YABuild Task State");
                }
            }

            @Override
            public void onFinished() {
                finished.run();
            }
        }.queue();
    }

    private static Snapshot read(Path root, String task, ProgressIndicator indicator) throws IOException, ExecutionException {
        var file = Files.createTempFile("yabuild-task-state-", ".json");
        try {
            var result = query(root, task, file, indicator, true);
            if (result.getExitCode() != 0 && (result.getStderr().contains("Unmatched arguments from index 0: 'task-state'")
                    || result.getStderr().contains("Unmatched argument at index 0: 'task-state'"))) {
                result = query(root, task, file, indicator, false);
            }
            if (result.getExitCode() != 0) {
                String diagnostic = result.getStderr().strip();
                if (diagnostic.isEmpty()) diagnostic = result.getStdout().strip();
                throw new IOException(diagnostic.isEmpty() ? "YABuild exited with code " + result.getExitCode() : diagnostic);
            }
            var state = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            return new Snapshot(state.get("saved").getAsBoolean(), state.get("inputs"), state.get("inputTypes"),
                    state.get("taskProducts"), state.get("output"));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static ProcessOutput query(Path root, String task, Path file, ProgressIndicator indicator, boolean useWrapper)
            throws IOException, ExecutionException {
        var command = BuildProcess.launcher(root, null, useWrapper)
                .withParameters("task-state", "-p", root.toString(), "--output-file", file.toString(), task);
        var result = new CapturingProcessHandler(command).runProcessWithProgressIndicator(indicator);
        if (result.isCancelled()) throw new ProcessCanceledException();
        indicator.checkCanceled();
        return result;
    }

    @Override
    protected JComponent createCenterPanel() {
        var tabs = new JBTabbedPane();
        tabs.addTab("Inputs", TaskStatePanel.inputs(snapshot.inputs(), snapshot.inputTypes(), snapshot.taskProducts()));
        tabs.addTab("Output", TaskStatePanel.create("Output", snapshot.output()));
        return tabs;
    }

    @Override
    protected Action[] createActions() {
        return new Action[] { getCancelAction() };
    }

    @Override
    protected String getDimensionServiceKey() {
        return "YABuild.TaskStateViewer";
    }
}
