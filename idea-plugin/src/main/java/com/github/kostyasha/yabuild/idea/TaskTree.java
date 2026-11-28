package com.github.kostyasha.yabuild.idea;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.util.IconLoader;
import com.intellij.ui.ColoredTreeCellRenderer;
import com.intellij.ui.RowIcon;
import com.intellij.ui.treeStructure.Tree;
import org.jetbrains.annotations.NotNull;

import javax.swing.Icon;
import javax.swing.JTree;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

final class TaskTree extends Tree {
    private static final Icon MODULE_ICON = IconLoader.getIcon("/icons/module-box.svg", TaskTree.class);
    private static final Icon ALWAYS_RUN_ICON = new RowIcon(AllIcons.Actions.Compile,
            IconLoader.getIcon("/icons/always-run.svg", TaskTree.class));
    private Set<String> alwaysRun = Set.of();

    private enum Section {
        TASKS("Tasks"),
        SAVED_STATE("Saved State");

        private final String title;

        Section(String title) {
            this.title = title;
        }

        @Override
        public String toString() {
            return title;
        }
    }

    private record TaskGroups(DefaultMutableTreeNode tasks, DefaultMutableTreeNode savedState) {}

    private record TaskItem(String fullPath, Section section) {
        @Override
        public String toString() {
            return fullPath.substring(fullPath.indexOf(':') + 1);
        }
    }

    TaskTree() {
        super(new DefaultTreeModel(null));
        setRootVisible(true);
        setShowsRootHandles(true);
        getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        setCellRenderer(new ColoredTreeCellRenderer() {
            @Override
            public void customizeCellRenderer(@NotNull JTree tree, Object value, boolean selected, boolean expanded,
                                              boolean leaf, int row, boolean hasFocus) {
                if (!(value instanceof DefaultMutableTreeNode node)) return;
                var item = node.getUserObject();
                if (item == null) return;
                append(item.toString());
                if (item instanceof TaskItem task) {
                    if (task.section() == Section.SAVED_STATE) setIcon(AllIcons.Actions.Find);
                    else setIcon(alwaysRun.contains(task.fullPath()) ? ALWAYS_RUN_ICON : AllIcons.Actions.Compile);
                } else if (item instanceof Section) {
                    setIcon(AllIcons.Nodes.Folder);
                } else {
                    setIcon(node.isRoot() ? AllIcons.Nodes.Project : MODULE_ICON);
                }
            }
        });
    }

    void setAlwaysRun(List<String> paths) {
        alwaysRun = Set.copyOf(paths);
        repaint();
    }

    String selectedTask() {
        var task = selectedItem();
        return task != null && task.section() == Section.TASKS ? task.fullPath() : null;
    }

    String selectedSavedStateTask() {
        var task = selectedItem();
        return task != null && task.section() == Section.SAVED_STATE ? task.fullPath() : null;
    }

    String taskForInspection() {
        var task = selectedItem();
        return task == null ? null : task.fullPath();
    }

    private TaskItem selectedItem() {
        if (getLastSelectedPathComponent() instanceof DefaultMutableTreeNode node
                && node.getUserObject() instanceof TaskItem task) {
            return task;
        }
        return null;
    }

    void clearTasks() {
        setModel(new DefaultTreeModel(null));
        getEmptyText().setText("Sync to load tasks from a YABuild project");
    }

    void showTasks(Path directory, List<String> paths) {
        var previous = selectedItem();
        Path name = directory.getFileName();
        var root = new DefaultMutableTreeNode(name == null ? directory.toString() : name.toString());
        var modules = new HashMap<String, DefaultMutableTreeNode>();
        var taskGroups = new HashMap<DefaultMutableTreeNode, TaskGroups>();
        TreePath selection = null;
        for (String path : paths) {
            var parent = root;
            String modulePath = path.substring(2, path.indexOf(':'));
            String prefix = "";
            if (!modulePath.isEmpty()) {
                for (String segment : modulePath.split("/")) {
                    prefix += "/" + segment;
                    var module = modules.get(prefix);
                    if (module == null) {
                        module = new DefaultMutableTreeNode(segment);
                        parent.add(module);
                        modules.put(prefix, module);
                    }
                    parent = module;
                }
            }
            var groups = taskGroups.computeIfAbsent(parent, module -> {
                var tasks = new DefaultMutableTreeNode(Section.TASKS);
                var savedState = new DefaultMutableTreeNode(Section.SAVED_STATE);
                module.insert(tasks, 0);
                module.insert(savedState, 1);
                return new TaskGroups(tasks, savedState);
            });
            var task = new TaskItem(path, Section.TASKS);
            var state = new TaskItem(path, Section.SAVED_STATE);
            var taskLeaf = new DefaultMutableTreeNode(task, false);
            var stateLeaf = new DefaultMutableTreeNode(state, false);
            groups.tasks().add(taskLeaf);
            groups.savedState().add(stateLeaf);
            if (task.equals(previous)) selection = new TreePath(taskLeaf.getPath());
            if (state.equals(previous)) selection = new TreePath(stateLeaf.getPath());
        }
        setModel(new DefaultTreeModel(root, true));
        expandRow(0);
        var rootGroups = taskGroups.get(root);
        if (rootGroups != null) expandPath(new TreePath(rootGroups.tasks().getPath()));
        if (selection != null) {
            setSelectionPath(selection);
            scrollPathToVisible(selection);
        }
    }
}
