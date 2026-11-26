package com.github.kostyasha.yabuild.idea;

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer;
import com.intellij.codeInsight.daemon.LineMarkerInfo;
import com.intellij.codeInsight.daemon.LineMarkerProvider;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.editor.markup.GutterIconRenderer;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.popup.JBPopupFactory;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiWhiteSpace;
import com.intellij.ui.awt.RelativePoint;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class TaskGutterProvider implements LineMarkerProvider, DumbAware {
    private record FileTasks(long stamp, Map<Integer, List<String>> byLine) {}
    private record Index(Map<VirtualFile, FileTasks> files, Consumer<String> run) {}
    private static final Key<Index> INDEX = Key.create("yabuild.taskDeclarations");

    static void publish(Project project, List<BuildSession.Declaration> declarations, Consumer<String> run) {
        var files = new HashMap<VirtualFile, FileTasks>();
        for (var declaration : declarations) {
            var file = LocalFileSystem.getInstance().findFileByNioFile(declaration.file());
            if (file == null) continue;
            var tasks = files.computeIfAbsent(file, f -> new FileTasks(f.getModificationStamp(), new HashMap<>()));
            tasks.byLine().computeIfAbsent(declaration.line(), line -> new ArrayList<>()).add(declaration.task());
        }
        project.putUserData(INDEX, new Index(files, run));
        DaemonCodeAnalyzer.getInstance(project).restart();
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
        String label = names.size() == 1 ? "Run " + names.get(0) : "Run YABuild task…";
        Consumer<String> run = name -> {
            if (project.getUserData(INDEX) == index && file.getModificationStamp() == tasks.stamp()
                    && !manager.isDocumentUnsaved(document)) index.run().accept(name);
        };
        return new LineMarkerInfo<>(element, range, AllIcons.Actions.Execute, ignored -> label, (event, ignored) -> {
            if (names.size() == 1) run.accept(names.get(0));
            else JBPopupFactory.getInstance().createPopupChooserBuilder(names).setTitle(label)
                    .setItemChosenCallback(run::accept).createPopup().show(new RelativePoint(event));
        }, GutterIconRenderer.Alignment.LEFT, () -> label);
    }
}
