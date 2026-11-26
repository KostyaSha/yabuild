package com.github.kostyasha.yabuild.idea;

import com.google.gson.JsonObject;
import com.intellij.execution.Executor;
import com.intellij.execution.RunContentDescriptorIdImplKt;
import com.intellij.execution.configurations.RunProfile;
import com.intellij.execution.configurations.RunProfileState;
import com.intellij.execution.executors.DefaultRunExecutor;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.process.ProcessOutputType;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.execution.testframework.TestConsoleProperties;
import com.intellij.execution.testframework.sm.SMTestRunnerConnectionUtil;
import com.intellij.execution.testframework.sm.runner.SMTRunnerConsoleProperties;
import com.intellij.execution.ui.RunContentDescriptor;
import com.intellij.execution.ui.RunContentManager;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import org.jetbrains.annotations.NotNull;

import javax.swing.Icon;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

final class TestRunSession {
    private final TestProcess process;
    private final Map<String, TaskTests> tasks = new HashMap<>();

    private TestRunSession(TestProcess process) {
        this.process = process;
    }

    static TestRunSession open(Project project, String title, ProcessHandler build) {
        var session = new TestRunSession(new TestProcess(build));
        ApplicationManager.getApplication().invokeAndWait(() -> {
            if (project.isDisposed()) return;
            var executor = DefaultRunExecutor.getRunExecutorInstance();
            var properties = new SMTRunnerConsoleProperties(project, new Profile(title), "YABuild", executor);
            properties.setIdBasedTestTree(true);
            properties.setPrintTestingStartedTime(false);
            properties.setIfUndefined(TestConsoleProperties.HIDE_PASSED_TESTS, false);
            properties.setIfUndefined(TestConsoleProperties.HIDE_IGNORED_TEST, false);
            var console = SMTestRunnerConnectionUtil.createConsole(properties);
            console.attachToProcess(session.process);
            var descriptor = new RunContentDescriptor(console, session.process, console.getComponent(), title);
            descriptor.setId(RunContentDescriptorIdImplKt.storeGlobally(descriptor, descriptor.getCoroutineScope()));
            descriptor.setActivateToolWindowWhenAdded(false);
            Disposer.register(descriptor, console);
            RunContentManager.getInstance(project).showRunContent(executor, descriptor);
            session.process.startNotify();
        }, ModalityState.any());
        return session;
    }

    void event(String task, JsonObject record) {
        String kind = record.get("kind").getAsString();
        switch (kind) {
            case "RUN_STARTED" -> {
                tasks.put(task, new TaskTests());
                send("testSuiteStarted", Map.of("name", task, "nodeId", task, "parentNodeId", "0"));
            }
            case "RUN_FINISHED" -> {
                var run = tasks.remove(task);
                if (run == null) return;
                if (record.has("text") && (!run.failed || !run.nodes.isEmpty())) {
                    // A launcher failure can arrive without any JUnit failure event.
                    String runner = task + "/launcher";
                    send("testStarted", Map.of("name", "JUnit launcher", "nodeId", runner, "parentNodeId", task));
                    send("testFailed", Map.of("name", "JUnit launcher", "nodeId", runner,
                            "message", record.get("text").getAsString(), "error", "true"));
                }
                if (run.nodes.isEmpty()) send("testSuiteFinished", Map.of("name", task, "nodeId", task));
            }
            default -> {
                var run = tasks.get(task);
                if (run != null) nodeEvent(task, run, kind, record);
            }
        }
    }

    private void nodeEvent(String task, TaskTests run, String kind, JsonObject record) {
        String id = task + "/" + record.get("id").getAsString();
        String name = record.get("name").getAsString();
        boolean suite = record.get("suite").getAsBoolean();
        var attrs = new HashMap<>(Map.of("name", name, "nodeId", id));
        switch (kind) {
            case "STARTED" -> {
                run.nodes.put(id, new TestNode());
                attrs.put("parentNodeId", record.has("parentId")
                        ? task + "/" + record.get("parentId").getAsString() : task);
                send(suite ? "testSuiteStarted" : "testStarted", attrs);
            }
            case "FAILED", "SKIPPED" -> {
                var node = run.nodes.get(id);
                if (node != null) {
                    node.outcome = kind;
                    node.message = record.get("text").getAsString();
                    if (record.has("details")) node.details = record.get("details").getAsString();
                }
            }
            case "OUTPUT" -> {
                attrs.put("out", record.get("text").getAsString());
                send(record.get("stderr").getAsBoolean() ? "testStdErr" : "testStdOut", attrs);
            }
            case "FINISHED" -> {
                var node = run.nodes.remove(id);
                if (node == null) return;
                attrs.put("duration", record.get("durationMillis").getAsString());
                // In an ID-based tree, failed and ignored messages also terminate the node.
                switch (node.outcome) {
                    case "FAILED" -> {
                        run.failed = true;
                        attrs.put("message", node.message);
                        attrs.put("details", node.details);
                        send("testFailed", attrs);
                    }
                    case "SKIPPED" -> {
                        attrs.put("message", node.message);
                        send("testIgnored", attrs);
                    }
                    default -> send(suite ? "testSuiteFinished" : "testFinished", attrs);
                }
            }
        }
    }

    private void send(String kind, Map<String, String> attrs) {
        var message = new StringBuilder("##teamcity[").append(kind);
        attrs.forEach((key, value) -> message.append(' ').append(key).append("='")
                .append(value.replace("|", "||").replace("'", "|'").replace("\n", "|n")
                        .replace("\r", "|r").replace("[", "|[").replace("]", "|]"))
                .append('\''));
        process.notifyTextAvailable(message.append(']').toString(), ProcessOutputType.STDOUT);
    }

    void finish(int exitCode) {
        process.finish(exitCode);
    }

    private static final class TaskTests {
        final Map<String, TestNode> nodes = new HashMap<>();
        boolean failed;
    }

    private static final class TestNode {
        String outcome = "";
        String message;
        String details;
    }

    private record Profile(String name) implements RunProfile {
        @Override public @NotNull String getName() { return name; }
        @Override public Icon getIcon() { return null; }
        @Override public RunProfileState getState(@NotNull Executor executor, @NotNull ExecutionEnvironment environment) {
            return null;
        }
    }

    // The real build process can exit before its last events have been consumed.
    private static final class TestProcess extends ProcessHandler {
        private volatile ProcessHandler build;

        TestProcess(ProcessHandler build) {
            this.build = build;
        }

        void finish(int exitCode) {
            build = null;
            notifyProcessTerminated(exitCode);
        }

        @Override protected void destroyProcessImpl() {
            var running = build;
            if (running != null) running.destroyProcess();
        }
        @Override protected void detachProcessImpl() { destroyProcessImpl(); }
        @Override public boolean detachIsDefault() { return false; }
        @Override public OutputStream getProcessInput() { return null; }
    }
}
