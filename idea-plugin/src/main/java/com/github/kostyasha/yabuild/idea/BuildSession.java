package com.github.kostyasha.yabuild.idea;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.intellij.build.DefaultBuildDescriptor;
import com.intellij.build.BuildViewManager;
import com.intellij.build.BuildTreeConsoleView;
import com.intellij.build.BuildTreeFilters;
import com.intellij.build.ExecutionNode;
import com.intellij.build.FilePosition;
import com.intellij.build.events.MessageEvent;
import com.intellij.build.events.FinishEvent;
import com.intellij.build.events.ProgressBuildEvent;
import com.intellij.build.events.impl.FailureResultImpl;
import com.intellij.build.events.impl.SuccessResultImpl;
import com.intellij.build.process.BuildProcessHandler;
import com.intellij.build.progress.BuildProgress;
import com.intellij.build.progress.BuildProgressDescriptor;
import com.intellij.build.progress.BuildProgressDescriptorImpl;
import com.intellij.execution.actions.StopProcessAction;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.process.ProcessOutputType;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.ActionGroup;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.PlatformCoreDataKeys;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.wm.StatusBar;
import com.intellij.util.ui.tree.TreeUtil;
import org.jetbrains.annotations.NotNull;

import javax.swing.JTree;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class BuildSession {
    interface TaskActions {
        DefaultActionGroup forTask(Path directory, String path);
        boolean canRerun();
        void rerun(Path directory, List<String> paths);
        void rerunTest(Path directory, BuildTestTree.Selection test);
    }

    volatile Map<String, TaskSource> declarations = Map.of();
    private final Project project;
    private final String title;
    private final BuildViewManager view;
    private final BuildStopHandler stopHandler = new BuildStopHandler();
    private TestRunSession tests;
    private final BuildProgress<BuildProgressDescriptor> root;
    private final Path directory;
    private final Map<String, BuildProgress<?>> active = new HashMap<>();
    private final Map<String, BuildTestTree> testTrees = new HashMap<>();
    private volatile Set<String> runnablePaths = Set.of();
    private boolean header;
    private List<String> paths;
    IdeaSourceLayout sourceLayout;
    List<String> scriptClasspath = List.of();
    Map<String, String> moduleProjectRoots = Map.of();

    BuildSession(Project project, Path directory, String title, boolean loading, TaskActions actions) {
        this.project = project;
        this.directory = directory;
        this.title = title;
        var descriptor = new DefaultBuildDescriptor(new Object(), title, directory.toString(), System.currentTimeMillis());
        descriptor.setActivateToolWindowWhenAdded(!loading);
        descriptor.setActivateToolWindowWhenFailed(true);
        descriptor.withProcessHandler(stopHandler, null);
        descriptor.withExecutionFilter(new BuildDeclarationFilter(project, directory));
        // IDEA includes restart actions in the Build popup even with multiple rows selected.
        if (actions != null) descriptor.withRestartAction(forceRerun(actions, null));
        descriptor.withContextAction(node -> {
            if (actions != null && node != null && node.getResult() instanceof BuildTestTree.SelectableResult test) {
                return new DefaultActionGroup(rerunTest(actions, test.selection()));
            }
            String path = taskPath(node);
            if (path == null) return ActionGroup.EMPTY_GROUP;
            var group = actions == null ? new DefaultActionGroup() : actions.forTask(directory, path);
            if (actions != null) group.add(forceRerun(actions, path));
            var source = declarations.get(path);
            if (source != null) {
                group.add(DumbAwareAction.create("Go to Declaration", AllIcons.Actions.EditSource, event -> {
                    if (!source.open(project)) StatusBar.Info.set("Run the build again to update the declaration location", project);
                }));
            }
            return group;
        });
        view = project.getService(BuildViewManager.class);
        root = BuildViewManager.createBuildProgress(project).start(new BuildProgressDescriptorImpl(descriptor));
    }

    private DumbAwareAction rerunTest(TaskActions actions, BuildTestTree.Selection test) {
        return new DumbAwareAction("Rerun Test", "Run " + test.name() + " again", AllIcons.Actions.Rerun) {
            @Override public @NotNull ActionUpdateThread getActionUpdateThread() { return ActionUpdateThread.EDT; }

            @Override public void update(@NotNull AnActionEvent event) {
                event.getPresentation().setEnabled(actions.canRerun());
            }

            @Override public void actionPerformed(@NotNull AnActionEvent event) {
                if (actions.canRerun()) actions.rerunTest(directory, test);
            }
        };
    }

    private String taskPath(ExecutionNode node) {
        // Direct task rows are below the build node and invisible tree root.
        var parent = node == null ? null : node.getParent();
        if (parent == null || parent.getParent() == null || parent.getParent().getParent() != null) return null;
        String path = node.getName();
        return path != null && runnablePaths.contains(path) ? path : null;
    }

    private DumbAwareAction forceRerun(TaskActions actions, String singlePath) {
        return new DumbAwareAction("Force Rerun", "Run the selected tasks even if they are up to date",
                AllIcons.Actions.Rerun) {
            @Override
            public @NotNull ActionUpdateThread getActionUpdateThread() {
                return ActionUpdateThread.EDT;
            }

            @Override
            public void update(@NotNull AnActionEvent event) {
                var paths = selectedPaths(event);
                event.getPresentation().setVisible(!paths.isEmpty());
                event.getPresentation().setEnabled(actions.canRerun());
                event.getPresentation().setText(paths.size() > 1 ? "Force Rerun " + paths.size() + " Tasks" : "Force Rerun");
            }

            @Override
            public void actionPerformed(@NotNull AnActionEvent event) {
                var paths = selectedPaths(event);
                if (!paths.isEmpty() && actions.canRerun()) actions.rerun(directory, paths);
            }

            private List<String> selectedPaths(AnActionEvent event) {
                var component = event.getData(PlatformCoreDataKeys.CONTEXT_COMPONENT);
                if (component instanceof JTree tree) {
                    if (singlePath != null || !"BuildView".equals(event.getPlace())) return List.of();
                    var selection = tree.getSelectionPaths();
                    if (selection == null) return List.of();
                    return Arrays.stream(selection)
                            .map(path -> taskPath(TreeUtil.getLastUserObject(ExecutionNode.class, path)))
                            .filter(java.util.Objects::nonNull).distinct().toList();
                }
                // The split Build view currently supplies a single node through its context action.
                return singlePath != null && event.getData(BuildTreeConsoleView.COMPONENT_KEY) != null
                        ? List.of(singlePath) : List.of();
            }
        };
    }

    void bindProcess(ProcessHandler handler) {
        stopHandler.bind(handler);
    }

    boolean isStopRequested() {
        return stopHandler.isProcessTerminating()
                || Boolean.TRUE.equals(stopHandler.getUserData(ProcessHandler.TERMINATION_REQUESTED));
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
                var scopes = record.getAsJsonObject("sourceScopes");
                sourceLayout = scopes == null ? null : IdeaSourceLayout.read(directory, scopes, record.getAsJsonObject("moduleDirectories"));
                var classpath = record.getAsJsonArray("scriptClasspath");
                if (classpath != null) scriptClasspath = classpath.asList().stream().map(JsonElement::getAsString).toList();
                var projectRoots = record.getAsJsonObject("moduleProjectRoots");
                if (projectRoots != null) {
                    var roots = new LinkedHashMap<String, String>();
                    projectRoots.entrySet().forEach(entry -> roots.put(entry.getKey(), entry.getValue().getAsString()));
                    moduleProjectRoots = Map.copyOf(roots);
                }
                JsonObject locations = record.getAsJsonObject("declarations");
                var sources = new LinkedHashMap<String, TaskSource>();
                for (JsonElement item : record.getAsJsonArray("paths")) {
                    String name = item.getAsString();
                    paths.add(name);
                    if (locations != null && locations.has(name)) {
                        var source = locations.getAsJsonObject(name);
                        Path location = directory.resolve(source.get("file").getAsString()).normalize();
                        int lineNumber = source.get("line").getAsInt();
                        var file = LocalFileSystem.getInstance().findFileByNioFile(location);
                        if (file != null && lineNumber > 0) sources.put(name, new TaskSource(file, lineNumber, file.getModificationStamp()));
                    }
                }
                declarations = Collections.unmodifiableMap(sources);
                runnablePaths = Set.copyOf(paths);
            }
            case "test" -> {
                testEvent(path, record);
            }
            case "message" -> {
                var node = path == null ? root : task(path);
                showMessage(node, directory, record);
            }
            case "progress" -> view.onEvent(root.getId(), ProgressBuildEvent.builder(task(path).getId(), path)
                    .withParentId(root.getId()).withHint(record.get("detail").getAsString()).build());
            case "inputPrepared" -> {
                String text = record.has("text") ? record.get("text").getAsString()
                        : "Prepared input '" + record.get("field").getAsString() + "'";
                task(path).output(text + "\n", ProcessOutputType.STDOUT);
            }
            case "finished" -> {
                var node = task(path);
                var tree = testTrees.remove(path);
                if (tree != null) tree.cancel();
                String result = record.get("result").getAsString();
                var outcome = switch (result) {
                    case "SUCCESS", "UPTODATE" -> new SuccessResultImpl(result.equals("UPTODATE"));
                    case "FAIL" -> new FailureResultImpl();
                    default -> throw new IOException("Unknown task result: " + result);
                };
                view.onEvent(root.getId(), FinishEvent.builder(node.getId(), path, outcome)
                        .withParentId(root.getId()).withHint(result).build());
                active.remove(path);
            }
        }
    }

    private void testEvent(String path, JsonObject record) throws IOException {
        String kind = record.get("kind").getAsString();
        switch (kind) {
            case "RUN_STARTED" -> {
                testTrees.put(path, new BuildTestTree(task(path), path));
                if (tests == null) {
                    // Keep passed and skipped tests visible in this build without changing IDEA's saved filter.
                    ApplicationManager.getApplication().invokeLater(() -> {
                        var build = view.getBuildView(root.getId());
                        if (build != null) build.addFilter(BuildTreeFilters.getSUCCESSFUL_STEPS_FILTER());
                    }, project.getDisposed());
                    tests = TestRunSession.open(project, title + " · Tests", stopHandler);
                }
            }
            case "RUN_FINISHED" -> {
                var tree = testTrees.remove(path);
                if (tree != null) tree.finish(record);
            }
            default -> {
                var tree = testTrees.get(path);
                if (tree != null) tree.event(kind, record);
            }
        }
        if (tests != null) tests.event(path, record);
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
        if (tests != null) tests.finish(0);
        root.finish();
        stopHandler.finish(0);
        return paths;
    }

    void abort(String error) {
        if (tests != null) tests.finish(1);
        testTrees.values().forEach(BuildTestTree::cancel);
        testTrees.clear();
        active.forEach((path, node) -> node.cancel(System.currentTimeMillis(), path));
        if (error == null) {
            root.cancel();
        } else {
            root.output(error + "\n", ProcessOutputType.STDERR);
            root.fail(System.currentTimeMillis(), error);
        }
        stopHandler.finish(1);
    }

    // Build owns this handler's console. The real process and JSON events already route output.
    private final class BuildStopHandler extends BuildProcessHandler {
        private volatile ProcessHandler delegate;

        void bind(ProcessHandler process) {
            delegate = process;
            if (isStopRequested()) StopProcessAction.stopProcess(process);
        }

        void finish(int exitCode) {
            delegate = null;
            notifyProcessTerminated(exitCode);
        }

        @Override public String getExecutionName() { return title; }
        @Override public OutputStream getProcessInput() { return null; }
        @Override public boolean detachIsDefault() { return false; }

        @Override protected void destroyProcessImpl() {
            StopProcessAction.stopProcess(delegate);
        }

        @Override protected void detachProcessImpl() {
            notifyProcessDetached();
        }
    }
}
