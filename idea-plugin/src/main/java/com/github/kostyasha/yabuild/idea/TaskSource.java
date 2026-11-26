package com.github.kostyasha.yabuild.idea;

import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.OpenFileDescriptor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiManager;

record TaskSource(VirtualFile file, int line, long stamp) {
    boolean open(Project project) {
        var manager = FileDocumentManager.getInstance();
        var document = file.isValid() ? manager.getDocument(file) : null;
        if (document == null || manager.isDocumentUnsaved(document)
                || file.getModificationStamp() != stamp || line > document.getLineCount()) return false;
        new OpenFileDescriptor(project, file, line - 1, 0).navigate(true);
        return true;
    }

    PsiElement element(Project project) {
        var manager = FileDocumentManager.getInstance();
        var document = file.isValid() ? manager.getDocument(file) : null;
        if (document == null || manager.isDocumentUnsaved(document)
                || file.getModificationStamp() != stamp || line > document.getLineCount()) return null;
        var psi = PsiManager.getInstance(project).findFile(file);
        if (psi == null) return null;
        var text = document.getCharsSequence();
        int start = document.getLineStartOffset(line - 1);
        int end = document.getLineEndOffset(line - 1);
        while (start < end && Character.isWhitespace(text.charAt(start))) start++;
        return psi.findElementAt(start);
    }
}
