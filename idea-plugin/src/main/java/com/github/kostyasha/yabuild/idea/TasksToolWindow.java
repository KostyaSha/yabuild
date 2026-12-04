package com.github.kostyasha.yabuild.idea;

import com.intellij.execution.ProgramRunnerUtil;
import com.intellij.execution.RunManager;
import com.intellij.execution.RunManagerListener;
import com.intellij.execution.RunnerAndConfigurationSettings;
import com.intellij.execution.configurations.ConfigurationTypeUtil;
import com.intellij.execution.configurations.RuntimeConfigurationError;
import com.intellij.execution.impl.RunDialog;
import com.intellij.execution.ExecutionException;
import com.intellij.execution.executors.DefaultDebugExecutor;
import com.intellij.execution.executors.DefaultRunExecutor;
import com.intellij.execution.process.ProcessEvent;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.process.ProcessListener;
import com.intellij.execution.runners.ExecutionEnvironmentBuilder;
import com.intellij.execution.runners.ProgramRunner;
import com.intellij.execution.ui.RunContentDescriptor;
import com.intellij.icons.AllIcons;
import com.intellij.ide.impl.TrustedProjects;
import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.DumbAwareToggleAction;
import com.intellij.ui.PopupHandler;
import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.WriteIntentReadAction;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.fileEditor.OpenFileDescriptor;
import com.intellij.openapi.vfs.JarFileSystem;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextField;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public final class TasksToolWindow implements ToolWindowFactory, DumbAware {
    private static final Logger LOG = Logger.getInstance(TasksToolWindow.class);

    @Override
    public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow window) {
        var panel = new TaskPanel(project);
        var manager = window.getContentManager();
        var content = manager.getFactory().createContent(panel, "", false);
        content.setDisposer(panel);
        content.setPreferredFocusableComponent(panel.tasks);
        manager.addContent(content);
    }

    private static final class TaskPanel extends JPanel implements Disposable, BuildSession.TaskActions {
        private enum Mode { RUN, DEBUG, AUTO_SYNC }

        private static final String AUTO_SYNC = "yabuild.autoSync";
        private static final String EXPLAIN = "yabuild.explain";
        private final Project project;
        private AutoSync autoSync;
        private Path directory;
        private final TaskTree tasks = new TaskTree();
        private final ActionToolbar toolbar;
        private final JBTextField jobs = new JBTextField(4);
        private final JBLabel status = new JBLabel();
        private IdeaSourceLayout sourceLayout;
        private Path distributionDocs;
        private boolean busy;
        private volatile boolean disposed;

        TaskPanel(Project project) {
            super(new BorderLayout());
            this.project = project;
            String saved = PropertiesComponent.getInstance(project).getValue("yabuild.root", project.getBasePath());
            if (saved != null) directory = Path.of(saved);
            AnAction sync = action("Sync", "Reload YABuild tasks, source roots and JVM classpaths", AllIcons.Actions.Refresh,
                    () -> directory != null, () -> execute(null, false));
            AnAction folder = action("Choose Folder…", "Choose a YABuild project folder", AllIcons.Actions.MenuOpen,
                    () -> true, this::chooseFolder);
            AnAction run = taskAction("Run", AllIcons.Actions.Execute, false);
            AnAction debug = taskAction("Debug", AllIcons.Actions.StartDebugger, true);
            AnAction inspect = inspectAction(() -> directory, tasks::taskForInspection);
            AnAction importLayout = action("Apply Source Layout", "Apply YABuild source roots to IntelliJ modules",
                    AllIcons.Actions.EditSource, () -> directory != null && sourceLayout != null
                            && sourceLayout.canApply(project, directory), this::applySourceLayout);
            AnAction documentation = action("YABuild Documentation", "Open the documentation for the active YABuild distribution",
                    AllIcons.FileTypes.Markdown, () -> distributionDocs != null, this::openDistributionDocs);
            var group = new DefaultActionGroup(sync, autoSyncAction(), explainAction(), folder, importLayout, documentation);
            group.addSeparator();
            group.add(run);
            group.add(debug);
            group.add(inspect);
            toolbar = ActionManager.getInstance().createActionToolbar("YABuild.TasksToolbar", group, true);
            toolbar.setTargetComponent(tasks);
            var header = new JPanel(new BorderLayout());
            header.add(toolbar.getComponent(), BorderLayout.CENTER);
            var workers = new JPanel(new FlowLayout(FlowLayout.TRAILING, 4, 0));
            var jobsLabel = new JBLabel("Jobs");
            jobs.getEmptyText().setText("Auto");
            jobs.setToolTipText("Maximum parallel tasks. Leave blank to use the processors available to YABuild.");
            jobsLabel.setLabelFor(jobs);
            workers.add(jobsLabel);
            workers.add(jobs);
            header.add(workers, BorderLayout.EAST);
            add(header, BorderLayout.NORTH);
            add(new JBScrollPane(tasks), BorderLayout.CENTER);
            add(status, BorderLayout.SOUTH);
            tasks.getEmptyText().setText("Sync to load tasks from a YABuild project");
            tasks.addTreeSelectionListener(e -> toolbar.updateActionsAsync());
            tasks.addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent event) {
                    if (event.isPopupTrigger() || SwingUtilities.isRightMouseButton(event)) {
                        tasks.setSelectionPath(tasks.getPathForLocation(event.getX(), event.getY()));
                    }
                }

                @Override
                public void mouseClicked(MouseEvent event) {
                    var clicked = tasks.getPathForLocation(event.getX(), event.getY());
                    if (event.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(event)
                            && clicked != null && clicked.equals(tasks.getSelectionPath())) {
                        var task = tasks.selectedSavedStateTask();
                        if (task != null) inspectSavedState(directory, task);
                        else executeSelected(false);
                    }
                }
            });
            var createConfiguration = action("Create Run Configuration…", "Save a run configuration for the selected task",
                    AllIcons.General.Settings, () -> tasks.selectedTask() != null && directory != null,
                    this::createRunConfiguration);
            var editConfiguration = action("Edit Configuration…", "Edit the selected run configuration", AllIcons.General.Settings,
                    () -> tasks.selectedConfiguration() != null, this::editRunConfiguration, this::selectedConfigurationName);
            PopupHandler.installPopupMenu(tasks, new DefaultActionGroup(run, debug, createConfiguration, editConfiguration,
                    inspect, declarationAction(), alwaysRunAction(() -> directory, tasks::selectedTask)), "YABuild.TaskPopup");
            showDirectory();
            watchRunConfigurations();
            refreshRunConfigurations();
            watchDirectory();
            if (autoSync != null) autoSync.request();
        }

        private void openDistributionDocs() {
            var docs = distributionDocs;
            if (docs == null) return;
            var file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(docs);
            if (file != null && docs.getFileName().toString().endsWith(".zip")) {
                var archive = JarFileSystem.getInstance().getJarRootForLocalFile(file);
                file = archive == null ? null : archive.findChild("README.md");
            }
            if (file != null) new OpenFileDescriptor(project, file).navigate(true);
        }

        private AnAction declarationAction() {
            return new DumbAwareAction("Go to Declaration", "Open the selected task declaration", AllIcons.Actions.EditSource) {
                @Override
                public @NotNull ActionUpdateThread getActionUpdateThread() {
                    return ActionUpdateThread.EDT;
                }

                @Override
                public void update(@NotNull AnActionEvent event) {
                    event.getPresentation().setEnabledAndVisible(!disposed
                            && TaskGutterProvider.declaration(project, tasks.selectedTask()) != null);
                }

                @Override
                public void actionPerformed(@NotNull AnActionEvent event) {
                    var source = TaskGutterProvider.declaration(project, tasks.selectedTask());
                    if (source == null || disposed) return;
                    if (!source.open(project)) status.setText("Sync tasks to update the declaration location");
                }
            };
        }

        private AnAction autoSyncAction() {
            return new DumbAwareToggleAction("Auto Sync", "Reload tasks when YABuild scripts change",
                    AllIcons.Actions.BuildAutoReloadChanges) {
                @Override
                public @NotNull ActionUpdateThread getActionUpdateThread() {
                    return ActionUpdateThread.EDT;
                }

                @Override
                public boolean isSelected(@NotNull AnActionEvent event) {
                    return PropertiesComponent.getInstance(project).getBoolean(AUTO_SYNC);
                }

                @Override
                public void setSelected(@NotNull AnActionEvent event, boolean selected) {
                    PropertiesComponent.getInstance(project).setValue(AUTO_SYNC, selected, false);
                    watchDirectory();
                    if (autoSync != null) autoSync.request();
                }
            };
        }

        private AnAction explainAction() {
            return new DumbAwareToggleAction("Explain", "Show why tasks run or are up to date", AllIcons.Actions.Help) {
                @Override
                public @NotNull ActionUpdateThread getActionUpdateThread() {
                    return ActionUpdateThread.EDT;
                }

                @Override
                public boolean isSelected(@NotNull AnActionEvent event) {
                    return PropertiesComponent.getInstance(project).getBoolean(EXPLAIN);
                }

                @Override
                public void setSelected(@NotNull AnActionEvent event, boolean selected) {
                    PropertiesComponent.getInstance(project).setValue(EXPLAIN, selected, false);
                }
            };
        }

        private void watchDirectory() {
            if (autoSync != null) autoSync.close();
            autoSync = directory != null && PropertiesComponent.getInstance(project).getBoolean(AUTO_SYNC)
                    ? new AutoSync(directory, () -> busy, () -> execute(directory, null, Mode.AUTO_SYNC)) : null;
        }

        private AnAction taskAction(String name, Icon icon, boolean debug) {
            return action(name, name + " selected task or configuration", icon,
                    () -> selectedExecutionName() != null, () -> executeSelected(debug), this::selectedExecutionName);
        }

        private String selectedExecutionName() {
            var configuration = selectedConfigurationName();
            return configuration == null ? tasks.selectedTask() : configuration;
        }

        private String selectedConfigurationName() {
            var configuration = tasks.selectedConfiguration();
            return configuration == null ? null : configuration.getName();
        }

        private void createRunConfiguration() {
            String task = tasks.selectedTask();
            if (directory == null || task == null) return;
            var type = ConfigurationTypeUtil.findConfigurationType(YabuildRunConfigurationType.class);
            var manager = RunManager.getInstance(project);
            String name = manager.suggestUniqueName("YABuild " + task, type);
            var settings = manager.createConfiguration(name, type);
            ((YabuildRunConfiguration) settings.getConfiguration()).setTarget(directory, task);
            if (RunDialog.editConfiguration(project, settings, "Create YABuild Run Configuration")) {
                manager.addConfiguration(settings);
                manager.setSelectedConfiguration(settings);
            }
        }

        private void editRunConfiguration() {
            var configuration = tasks.selectedConfiguration();
            if (configuration != null && RunManager.getInstance(project).hasSettings(configuration)) {
                RunDialog.editConfiguration(project, configuration, "Edit YABuild Run Configuration");
            }
        }

        private Map<String, List<RunnerAndConfigurationSettings>> runConfigurations(Path root) {
            var result = new HashMap<String, List<RunnerAndConfigurationSettings>>();
            var normalizedRoot = root.toAbsolutePath().normalize();
            var manager = RunManager.getInstance(project);
            for (var settings : manager.getConfigurationSettingsList(YabuildRunConfigurationType.class)) {
                if (settings.isTemporary() || !(settings.getConfiguration() instanceof YabuildRunConfiguration configuration)) continue;
                try {
                    if (configuration.projectDirectory().equals(normalizedRoot)) {
                        result.computeIfAbsent(configuration.modulePath(), ignored -> new ArrayList<>()).add(settings);
                    }
                } catch (RuntimeConfigurationError ignored) {
                    // A configuration without a valid project path cannot be associated with this root.
                }
            }
            return result;
        }

        private void refreshRunConfigurations() {
            if (disposed || project.isDisposed() || directory == null) return;
            var configurations = runConfigurations(directory);
            if (tasks.getModel().getRoot() != null) tasks.setRunConfigurations(configurations);
            else if (!configurations.isEmpty()) tasks.showTasks(directory, List.of(), configurations);
        }

        private void watchRunConfigurations() {
            project.getMessageBus().connect(this).subscribe(RunManagerListener.TOPIC, new RunManagerListener() {
                @Override
                public void runConfigurationAdded(@NotNull RunnerAndConfigurationSettings settings) {
                    refresh(settings);
                }

                @Override
                public void runConfigurationRemoved(@NotNull RunnerAndConfigurationSettings settings) {
                    refresh(settings);
                }

                @Override
                public void runConfigurationChanged(@NotNull RunnerAndConfigurationSettings settings) {
                    refresh(settings);
                }

                @Override
                public void stateLoaded(@NotNull RunManager manager, boolean firstLoad) {
                    scheduleRefresh();
                }

                private void refresh(RunnerAndConfigurationSettings settings) {
                    if (settings.getConfiguration() instanceof YabuildRunConfiguration) scheduleRefresh();
                }

                private void scheduleRefresh() {
                    ApplicationManager.getApplication().invokeLater(TaskPanel.this::refreshRunConfigurations, project.getDisposed());
                }
            });
        }

        private AnAction inspectAction(Supplier<Path> root, Supplier<String> task) {
            return action("Inspect Saved State", "View the task's saved inputs and output", AllIcons.Actions.Find,
                    () -> root.get() != null && task.get() != null, () -> inspectSavedState(root.get(), task.get()), task);
        }

        private void inspectSavedState(Path root, String task) {
            if (busy || disposed || root == null || task == null) return;
            if (!TrustedProjects.isTrusted(project)) {
                status.setText("Trust this project in IDEA to inspect saved task state");
                return;
            }
            setBusy(true);
            TaskStateViewer.open(project, root, task, () -> disposed, () -> {
                if (!disposed) setBusy(false);
            });
        }

        private AnAction action(String name, String description, Icon icon, BooleanSupplier available, Runnable perform) {
            return action(name, description, icon, available, perform, tasks::selectedTask);
        }

        private AnAction action(String name, String description, Icon icon, BooleanSupplier available, Runnable perform,
                                Supplier<String> popupTask) {
            return new DumbAwareAction(name, description, icon) {
                @Override
                public @NotNull ActionUpdateThread getActionUpdateThread() {
                    return ActionUpdateThread.EDT;
                }

                @Override
                public void update(@NotNull AnActionEvent event) {
                    event.getPresentation().setEnabled(!busy && !disposed && available.getAsBoolean());
                    if ("YABuild.TaskPopup".equals(event.getPlace())) {
                        String task = popupTask.get();
                        event.getPresentation().setVisible(task != null);
                        if (task != null) event.getPresentation().setText(name + " '" + task + "'");
                    }
                }

                @Override
                public void actionPerformed(@NotNull AnActionEvent event) {
                    if (!busy && !disposed && available.getAsBoolean()) perform.run();
                }
            };
        }

        private void chooseFolder() {
            var initial = directory == null ? null : LocalFileSystem.getInstance().findFileByNioFile(directory);
            FileChooser.chooseFile(FileChooserDescriptorFactory.createSingleFolderDescriptor(),
                    project, this, initial, selected -> {
                        directory = selected.toNioPath();
                        sourceLayout = null;
            distributionDocs = null;
                        watchDirectory();
                        TaskGutterProvider.clear(project);
                        PropertiesComponent.getInstance(project).setValue("yabuild.root", directory.toString());
                        tasks.clearTasks();
                        showDirectory();
                        refreshRunConfigurations();
                        execute(null, false);
                    });
        }

        private void showDirectory() {
            status.setText(directory == null ? "Choose a project folder" : directory.toString());
            status.setToolTipText(status.getText());
            tasks.setAlwaysRun(alwaysRunPaths(directory));
        }

        private List<String> alwaysRunPaths(Path root) {
            var paths = root == null ? null : PropertiesComponent.getInstance(project).getList(alwaysRunKey(root));
            return paths == null ? List.of() : List.copyOf(paths);
        }

        private static String alwaysRunKey(Path root) {
            return "yabuild.alwaysRun." + root.toAbsolutePath().normalize();
        }

        private AnAction alwaysRunAction(Supplier<Path> root, Supplier<String> task) {
            return new DumbAwareToggleAction("Always Run", "Run this task whenever it is part of a build", null) {
                @Override
                public @NotNull ActionUpdateThread getActionUpdateThread() { return ActionUpdateThread.EDT; }

                @Override
                public void update(@NotNull AnActionEvent event) {
                    super.update(event);
                    event.getPresentation().setEnabledAndVisible(!disposed && root.get() != null && task.get() != null);
                }

                @Override
                public boolean isSelected(@NotNull AnActionEvent event) {
                    var path = task.get();
                    return path != null && alwaysRunPaths(root.get()).contains(path);
                }

                @Override
                public void setSelected(@NotNull AnActionEvent event, boolean selected) {
                    var buildRoot = root.get();
                    var path = task.get();
                    if (disposed || buildRoot == null || path == null) return;
                    var updated = new ArrayList<>(alwaysRunPaths(buildRoot));
                    if (selected && !updated.contains(path)) updated.add(path);
                    if (!selected) updated.remove(path);
                    PropertiesComponent.getInstance(project).setList(alwaysRunKey(buildRoot), updated);
                    tasks.setAlwaysRun(alwaysRunPaths(directory));
                }
            };
        }

        private void applySourceLayout() {
            if (directory == null || sourceLayout == null) return;
            String summary = applySourceLayout(directory, sourceLayout);
            if (summary == null) return;
            status.setText(summary);
            status.setToolTipText(summary);
        }

        private String applySourceLayout(Path root, IdeaSourceLayout layout) {
            if (layout == null || !layout.canApply(project, root)) return null;
            if (!TrustedProjects.isTrusted(project)) return "Trust this project in IDEA to apply source layout";
            try {
                var result = layout.apply(project, root);
                String summary = "Source layout: " + result.modulesCreated() + " modules created, "
                        + result.added() + " roots added, " + result.removed() + " removed";
                if (result.conflicts() > 0) summary += ", " + result.conflicts() + " conflicting";
                return summary;
            } catch (ProcessCanceledException e) {
                throw e;
            } catch (RuntimeException e) {
                LOG.warn("Could not apply YABuild source layout for " + root, e);
                return "Could not apply source layout · " + (e.getMessage() == null ? e : e.getMessage());
            }
        }

        private void setBusy(boolean value) {
            busy = value;
            jobs.setEnabled(!value);
            if (!busy && autoSync != null) autoSync.onIdle();
            toolbar.updateActionsAsync();
        }

        private void executeSelected(boolean debug) {
            var configuration = tasks.selectedConfiguration();
            if (configuration != null) {
                if (busy || disposed) return;
                if (!TrustedProjects.isTrusted(project)) {
                    status.setText("Trust this project in IDEA to run YABuild");
                    return;
                }
                var manager = RunManager.getInstance(project);
                if (!manager.hasSettings(configuration)) return;
                manager.setSelectedConfiguration(configuration);
                var executor = debug ? DefaultDebugExecutor.getDebugExecutorInstance() : DefaultRunExecutor.getRunExecutorInstance();
                ProgramRunnerUtil.executeConfiguration(configuration, executor);
                return;
            }
            String task = tasks.selectedTask();
            if (task != null) execute(task, debug);
        }

        private void execute(String task, boolean debug) {
            execute(directory, task, debug ? Mode.DEBUG : Mode.RUN);
        }

        @Override
        public DefaultActionGroup forTask(Path root, String task) {
            return new DefaultActionGroup(
                    action("Run '" + task + "'", "Run this task", AllIcons.Actions.Execute,
                            () -> true, () -> execute(root, task, Mode.RUN)),
                    action("Debug '" + task + "'", "Debug this task", AllIcons.Actions.StartDebugger,
                            () -> true, () -> execute(root, task, Mode.DEBUG)),
                    inspectAction(() -> root, () -> task),
                    alwaysRunAction(() -> root, () -> task));
        }

        @Override
        public boolean canRerun() {
            return !busy && !disposed;
        }

        @Override
        public void rerun(Path root, List<String> paths) {
            execute(root, null, Mode.RUN, paths, null);
        }

        @Override
        public void rerunTest(Path root, BuildTestTree.Selection test) {
            execute(root, test.task(), Mode.RUN, List.of(), test);
        }

        private void execute(Path root, String task, Mode mode) {
            execute(root, task, mode, List.of(), null);
        }

        private void execute(Path root, String task, Mode mode, List<String> rerun, BuildTestTree.Selection test) {
            if (busy || disposed || root == null) return;
            if (!TrustedProjects.isTrusted(project)) {
                status.setText("Trust this project in IDEA to load or run tasks");
                return;
            }
            boolean loading = task == null && rerun.isEmpty();
            Integer workers = null;
            if (!loading && !jobs.getText().isBlank()) {
                try {
                    workers = Integer.valueOf(jobs.getText().strip());
                } catch (NumberFormatException ignored) {
                    // Report invalid text and out-of-range values the same way.
                }
                if (workers == null || workers < 1) {
                    status.setText("Jobs must be a positive integer or blank for Auto");
                    jobs.requestFocusInWindow();
                    return;
                }
            }
            if (mode != Mode.AUTO_SYNC) {
                WriteIntentReadAction.run(() -> FileDocumentManager.getInstance().saveAllDocuments());
                if (task == null && rerun.isEmpty() && autoSync != null) autoSync.clearPending();
            }
            Integer workerLimit = workers;
            boolean explain = PropertiesComponent.getInstance(project).getBoolean(EXPLAIN);
            var alwaysRun = loading ? List.<String>of() : alwaysRunPaths(root);
            if (loading) sourceLayout = null;
            String target = test != null ? task + " · " + test.name()
                    : rerun.isEmpty() ? task : String.join(", ", rerun);
            String title = loading ? "YABuild · Load tasks" : "YABuild " + target;
            setBusy(true);
            if (mode == Mode.DEBUG) {
                status.setText("Debugging " + task);
                debugTask(root, task, workerLimit, explain, alwaysRun);
                return;
            }
            status.setText(loading ? "Loading tasks…" : "Running " + target);
            new Task.Backgroundable(project, title, true) {
                private List<String> paths;
                private Map<String, TaskSource> declarations;
                private Map<String, String> moduleProjectRoots;
                private IdeaSourceLayout loadedLayout;
                private IdeaJvmClasspath jvmClasspath;
                private boolean jvmClasspathFailed;
                private YabuildScriptDistribution distribution;
                private String failure;

                @Override
                public void run(@NotNull ProgressIndicator indicator) {
                    var session = new BuildSession(project, root, title, loading, TaskPanel.this);
                    try (var build = BuildProcess.create(root, task, workerLimit, explain, session, rerun, alwaysRun,
                            test == null ? null : test.id())) {
                        build.process.startNotify();
                        paths = build.await(() -> disposed || project.isDisposed());
                        if (loading) {
                            declarations = session.declarations;
                            moduleProjectRoots = session.moduleProjectRoots;
                            loadedLayout = session.sourceLayout;
                            distribution = YabuildScriptDistribution.resolve(root, session.scriptClasspath, true);
                            if (mode != Mode.AUTO_SYNC && loadedLayout != null) {
                                try {
                                    indicator.setText("Resolving YABuild JVM classpaths");
                                    jvmClasspath = IdeaJvmClasspath.load(project, root, indicator);
                                } catch (ProcessCanceledException e) {
                                    throw e;
                                } catch (Exception e) {
                                    jvmClasspathFailed = true;
                                    LOG.warn("Could not resolve YABuild JVM classpaths for " + root, e);
                                }
                            }
                        }
                    } catch (ProcessCanceledException e) {
                        session.abort(null);
                        throw e;
                    } catch (Exception e) {
                        failure = e.getMessage() == null ? e.toString() : e.getMessage();
                        session.abort(failure);
                    }
                }

                @Override
                public void onSuccess() {
                    if (disposed || project.isDisposed()) return;
                    if (failure != null) {
                        status.setText("Failed · see Build output");
                    } else if (loading) {
                        sourceLayout = loadedLayout;
                        tasks.showTasks(root, paths, runConfigurations(root));
                        TaskGutterProvider.publish(project, root, paths, declarations, moduleProjectRoots, loadedLayout,
                                TaskPanel.this::execute);
                        distributionDocs = distribution.docs();
                        YabuildScriptClasspath.publish(project, root, distribution);
                        String summary = paths.size() + (paths.size() == 1 ? " task" : " tasks");
                        String layoutSummary = applySourceLayout(root, loadedLayout);
                        if (layoutSummary != null) summary += " · " + layoutSummary;
                        if (jvmClasspath != null) {
                            try {
                                jvmClasspath.apply(project);
                            } catch (RuntimeException e) {
                                jvmClasspathFailed = true;
                                LOG.warn("Could not apply YABuild JVM classpaths for " + root, e);
                            }
                        }
                        if (jvmClasspathFailed) summary += " · Could not import JVM classpaths";
                        status.setText(summary);
                        status.setToolTipText(summary);
                    } else {
                        status.setText("Finished " + target);
                    }
                }

                @Override
                public void onCancel() {
                    if (!disposed) status.setText("Cancelled");
                }

                @Override
                public void onFinished() {
                    if (!disposed) setBusy(false);
                }
            }.queue();
        }

        private void debugTask(Path root, String task, Integer workers, boolean explain, List<String> alwaysRun) {
            var done = new CompletableFuture<String>();
            done.thenAccept(message -> ApplicationManager.getApplication().invokeLater(() -> {
                if (!disposed) {
                    status.setText(message);
                    setBusy(false);
                }
            }, project.getDisposed()));
            try {
                var profile = new TaskDebugProfile(root, task, workers, explain, alwaysRun, project, this);
                var environment = ExecutionEnvironmentBuilder.create(project, DefaultDebugExecutor.getDebugExecutorInstance(), profile)
                        .build(new ProgramRunner.Callback() {
                            @Override
                            public void processStarted(RunContentDescriptor descriptor) {
                                var process = descriptor.getProcessHandler();
                                if (process == null) {
                                    processNotStarted();
                                    return;
                                }
                                process.addProcessListener(new ProcessListener() {
                                    @Override
                                    public void processTerminated(@NotNull ProcessEvent event) {
                                        done.complete(resultText(process, event.getExitCode()));
                                    }
                                });
                                Integer exit = process.getExitCode();
                                if (exit != null) done.complete(resultText(process, exit));
                            }

                            private String resultText(ProcessHandler process, int code) {
                                if (Boolean.TRUE.equals(process.getUserData(ProcessHandler.TERMINATION_REQUESTED))) {
                                    return "Cancelled";
                                }
                                return code == 0 ? "Finished " + task : "Debug process exited with code " + code;
                            }

                            @Override
                            public void processNotStarted() {
                                done.complete("Debugger did not start");
                            }

                            @Override
                            public void processNotStarted(Throwable error) {
                                done.complete("Debugger did not start: " + error.getMessage());
                            }
                        });
                environment.getRunner().execute(environment);
            } catch (ExecutionException e) {
                done.complete("Debugger did not start: " + e.getMessage());
            }
        }

        @Override
        public void dispose() {
            disposed = true;
            if (autoSync != null) autoSync.close();
            TaskGutterProvider.clear(project);
        }
    }
}
