package com.github.kostyasha.yabuild.idea;

import com.intellij.ide.impl.TrustedProjects;
import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.WriteIntentReadAction;
import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBList;
import com.intellij.ui.components.JBScrollPane;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.util.List;

public final class TasksToolWindow implements ToolWindowFactory, DumbAware {
    @Override
    public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow window) {
        var panel = new TaskPanel(project);
        var manager = window.getContentManager();
        var content = manager.getFactory().createContent(panel, "", false);
        content.setDisposer(panel);
        content.setPreferredFocusableComponent(panel.tasks);
        manager.addContent(content);
    }

    private static final class TaskPanel extends JPanel implements Disposable {
        private final Project project;
        private Path directory;
        private final JBList<String> tasks = new JBList<>();
        private final JButton load = new JButton("Load tasks");
        private final JButton run = new JButton("Run");
        private final JButton folder = new JButton("Choose folder…");
        private final JSpinner jobs = new JSpinner(new SpinnerNumberModel(1, 1, Integer.MAX_VALUE, 1));
        private final JBLabel status = new JBLabel();
        private boolean busy;
        private volatile boolean disposed;

        TaskPanel(Project project) {
            super(new BorderLayout());
            this.project = project;
            String saved = PropertiesComponent.getInstance(project).getValue("yabuild.root", project.getBasePath());
            if (saved != null) directory = Path.of(saved);
            var header = new JPanel(new GridLayout(0, 1));
            var location = new JPanel(new BorderLayout());
            location.add(folder, BorderLayout.WEST);
            location.add(status, BorderLayout.CENTER);
            header.add(location);
            var actions = new JPanel(new FlowLayout(FlowLayout.LEADING));
            actions.add(load);
            actions.add(run);
            actions.add(new JBLabel("Jobs"));
            actions.add(jobs);
            header.add(actions);
            add(header, BorderLayout.NORTH);
            add(new JBScrollPane(tasks), BorderLayout.CENTER);
            tasks.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            tasks.getEmptyText().setText("Load tasks from a YABuild project");
            tasks.addListSelectionListener(e -> updateButtons());
            load.addActionListener(e -> execute(null));
            run.addActionListener(e -> runSelected());
            tasks.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent event) {
                    if (event.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(event)
                            && tasks.getSelectedIndex() >= 0
                            && tasks.getCellBounds(tasks.getSelectedIndex(), tasks.getSelectedIndex()).contains(event.getPoint())) {
                        runSelected();
                    }
                }
            });
            folder.addActionListener(e -> {
                var initial = directory == null ? null : LocalFileSystem.getInstance().findFileByNioFile(directory);
                FileChooser.chooseFile(FileChooserDescriptorFactory.createSingleFolderDescriptor(),
                        project, this, initial, selected -> {
                            directory = selected.toNioPath();
                            TaskGutterProvider.clear(project);
                            PropertiesComponent.getInstance(project).setValue("yabuild.root", directory.toString());
                            tasks.setListData(new String[0]);
                            showDirectory();
                            execute(null);
                        });
            });
            showDirectory();
            updateButtons();
        }

        private void showDirectory() {
            status.setText(directory == null ? "Choose a project folder" : directory.toString());
            status.setToolTipText(status.getText());
        }

        private void updateButtons() {
            load.setEnabled(!busy && directory != null);
            run.setEnabled(!busy && tasks.getSelectedValue() != null);
            jobs.setEnabled(!busy);
            folder.setEnabled(!busy);
        }

        private void runSelected() {
            if (run.isEnabled()) execute(tasks.getSelectedValue());
        }

        private void execute(String task) {
            if (busy || directory == null) return;
            if (!TrustedProjects.isTrusted(project)) {
                status.setText("Trust this project in IDEA to load or run tasks");
                return;
            }
            WriteIntentReadAction.run(() -> FileDocumentManager.getInstance().saveAllDocuments());
            Path root = directory;
            int workers = (Integer) jobs.getValue();
            boolean loading = task == null;
            String title = loading ? "YABuild · Load tasks" : "YABuild " + task;
            busy = true;
            updateButtons();
            status.setText(loading ? "Loading tasks…" : "Running " + task);
            new Task.Backgroundable(project, title, true) {
                private List<String> paths;
                private List<BuildSession.Declaration> declarations;
                private String failure;

                @Override
                public void run(@NotNull ProgressIndicator indicator) {
                    var session = new BuildSession(project, root, title, loading);
                    try {
                        paths = BuildProcess.run(root, task, workers, session, indicator, () -> disposed || project.isDisposed());
                        if (loading) declarations = session.declarations;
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
                    if (disposed) return;
                    if (failure != null) {
                        status.setText("Failed · see Build output");
                    } else if (loading) {
                        String previous = tasks.getSelectedValue();
                        tasks.setListData(paths.toArray(String[]::new));
                        TaskGutterProvider.publish(project, declarations, TaskPanel.this::execute);
                        if (previous != null) tasks.setSelectedValue(previous, true);
                        tasks.getEmptyText().setText("No tasks in this project");
                        status.setText(paths.size() + " tasks");
                    } else {
                        status.setText("Finished " + task);
                    }
                }

                @Override
                public void onCancel() {
                    if (!disposed) status.setText("Cancelled");
                }

                @Override
                public void onFinished() {
                    busy = false;
                    if (!disposed) updateButtons();
                }
            }.queue();
        }

        @Override
        public void dispose() {
            disposed = true;
            TaskGutterProvider.clear(project);
        }
    }
}
