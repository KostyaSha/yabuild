package com.github.kostyasha.yabuild.idea;

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer;
import com.intellij.codeInsight.daemon.LineMarkerInfo;
import com.intellij.codeInsight.daemon.LineMarkerProvider;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.ActionGroup;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.editor.markup.GutterIconRenderer;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiWhiteSpace;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.nio.file.Path;

public final class TaskGutterProvider implements LineMarkerProvider, DumbAware {
    @FunctionalInterface
    interface TaskLauncher {
        void execute(String task, boolean debug);
    }

    private record FileTasks(long stamp, Map<Integer, List<String>> byLine) {}
    private record Index(Path root, List<String> paths, Map<VirtualFile, FileTasks> files,
                         Map<String, TaskSource> sources, Map<String, String> moduleProjectRoots,
                         IdeaSourceLayout sourceLayout, TaskLauncher launcher) {}
    private static final Key<Index> INDEX = Key.create("yabuild.taskDeclarations");

    static void publish(Project project, Path root, List<String> paths, Map<String, TaskSource> sources,
                        Map<String, String> moduleProjectRoots, IdeaSourceLayout sourceLayout, TaskLauncher launcher) {
        var files = new HashMap<VirtualFile, FileTasks>();
        sources.forEach((name, source) -> {
            var tasks = files.computeIfAbsent(source.file(), f -> new FileTasks(source.stamp(), new HashMap<>()));
            tasks.byLine().computeIfAbsent(source.line(), line -> new ArrayList<>()).add(name);
        });
        project.putUserData(INDEX, new Index(root, List.copyOf(paths), files, sources, moduleProjectRoots, sourceLayout, launcher));
        DaemonCodeAnalyzer.getInstance(project).restart();
    }

    static TaskSource declaration(Project project, String task) {
        var index = project.getUserData(INDEX);
        return index == null || task == null ? null : index.sources().get(task);
    }

    static List<String> paths(Project project) {
        var index = project.getUserData(INDEX);
        return index == null ? List.of() : index.paths();
    }

    static Path root(Project project) {
        var index = project.getUserData(INDEX);
        return index == null ? null : index.root();
    }

    static Path buildRootFor(Project project, Path source) {
        var index = project.getUserData(INDEX);
        return index != null && index.sourceLayout() != null && index.sourceLayout().owns(source) ? index.root() : null;
    }

    static String projectRoot(Project project, String module) {
        var index = project.getUserData(INDEX);
        return index == null ? "//" : index.moduleProjectRoots().getOrDefault(module, "//");
    }

    static String declarationModule(Project project, VirtualFile file) {
        var index = project.getUserData(INDEX);
        if (index == null) return null;
        var modules = index.sources().entrySet().stream().filter(entry -> entry.getValue().file().equals(file))
                .map(entry -> entry.getKey().substring(0, entry.getKey().lastIndexOf(':'))).distinct().toList();
        return modules.size() == 1 ? modules.get(0) : null;
    }

    static void clear(Project project) {
        project.putUserData(INDEX, null);
        if (!project.isDisposed()) DaemonCodeAnalyzer.getInstance(project).restart();
    }

    @Override
    public LineMarkerInfo<?> getLineMarkerInfo(@NotNull PsiElement element) {
        if (element.getFirstChild() != null || element instanceof PsiWhiteSpace) return null;
        var project = element.getProject();
        var index = project.getUserData(INDEX);
        if (index == null) return null;
        var file = element.getContainingFile().getVirtualFile();
        var tasks = index.files().get(file);
        if (tasks == null || file.getModificationStamp() != tasks.stamp()) return null;
        var manager = FileDocumentManager.getInstance();
        var document = manager.getCachedDocument(file);
        if (document == null || manager.isDocumentUnsaved(document)) return null;
        var range = element.getTextRange();
        if (range.isEmpty()) return null;
        int offset = range.getStartOffset();
        int line = document.getLineNumber(offset);
        var names = tasks.byLine().get(line + 1);
        if (names == null) return null;
        // Anchor one icon to the first non-whitespace leaf on the registration line.
        var text = document.getCharsSequence();
        for (int i = document.getLineStartOffset(line); i < offset; i++) {
            if (!Character.isWhitespace(text.charAt(i))) return null;
        }
        String label = names.size() == 1 ? "Run or debug " + names.get(0) : "Run or debug YABuild task";
        TaskLauncher launch = (name, debug) -> {
            if (!project.isDisposed() && project.getUserData(INDEX) == index && file.isValid()
                    && file.getModificationStamp() == tasks.stamp() && !manager.isDocumentUnsaved(document)) {
                index.launcher().execute(name, debug);
            }
        };
        return new LineMarkerInfo<>(element, range, AllIcons.Actions.Execute, ignored -> label, null,
                GutterIconRenderer.Alignment.LEFT, () -> label) {
            @Override
            public GutterIconRenderer createGutterRenderer() {
                return new LineMarkerGutterIconRenderer<>(this) {
                    @Override
                    public ActionGroup getPopupMenuActions() {
                        return taskActions(names, launch);
                    }

                    @Override
                    public boolean isNavigateAction() {
                        return true;
                    }
                };
            }
        };
    }

    private static ActionGroup taskActions(List<String> names, TaskLauncher launch) {
        var group = new DefaultActionGroup();
        for (String name : names) {
            if (group.getChildrenCount() > 0) group.addSeparator();
            group.add(DumbAwareAction.create("Run '" + name + "'", AllIcons.Actions.Execute,
                    event -> launch.execute(name, false)));
            group.add(DumbAwareAction.create("Debug '" + name + "'", AllIcons.Actions.StartDebugger,
                    event -> launch.execute(name, true)));
        }
        return group;
    }
}
