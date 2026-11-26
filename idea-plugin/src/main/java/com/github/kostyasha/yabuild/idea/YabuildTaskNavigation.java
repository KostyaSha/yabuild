package com.github.kostyasha.yabuild.idea;

import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler;
import com.intellij.openapi.editor.Editor;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import org.jetbrains.annotations.Nullable;

public final class YabuildTaskNavigation implements GotoDeclarationHandler {
    @Override
    public PsiElement @Nullable [] getGotoDeclarationTargets(PsiElement source, int offset, Editor editor) {
        if (source == null || source.getLanguage() != YabuildFileType.LANGUAGE) return null;
        var file = source.getContainingFile();
        var script = YabuildScript.of(file);
        var token = script.tokenAt(source.getTextOffset());
        if (token == null) return null;

        PsiElement target;
        if (token.string() && script.isTaskReference(token, offset)) {
            target = YabuildEditorSymbols.taskReference(file, script, token.value());
        } else {
            target = javaDeclaration(file, script, token, false);
        }
        return target == null ? null : new PsiElement[]{target.getNavigationElement()};
    }

    static PsiElement javaDeclaration(PsiFile file, YabuildScript script, YabuildScript.Token token,
                                      boolean bundledSources) {
        if (token.type() != YabuildLexer.WORD) return null;
        var owner = script.taskBlock(token.start());
        if (owner != null) {
            var task = YabuildEditorSymbols.findClass(file, script, owner.className(), bundledSources);
            var field = task == null ? null : task.findFieldByName(token.text(), true);
            if (field != null && field.hasAnnotation("com.github.kostyasha.yabuild.api.Input")) return field;
        }
        if (script.isTaskClassArgument(token.start()) || Character.isUpperCase(token.text().charAt(0))) {
            return YabuildEditorSymbols.findClass(file, script, script.qualifiedName(token), bundledSources);
        }
        return null;
    }
}
