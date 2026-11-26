package com.github.kostyasha.yabuild.idea;

import com.intellij.lang.documentation.DocumentationMarkup;
import com.intellij.lang.documentation.psi.PsiElementDocumentationTarget;
import com.intellij.model.Pointer;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.platform.backend.documentation.DocumentationResult;
import com.intellij.platform.backend.documentation.DocumentationTarget;
import com.intellij.platform.backend.documentation.DocumentationTargetProvider;
import com.intellij.platform.backend.presentation.TargetPresentation;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class YabuildDocumentationProvider implements DocumentationTargetProvider {
    @Override
    public @NotNull List<? extends DocumentationTarget> documentationTargets(@NotNull PsiFile file, int offset) {
        if (file.getLanguage() != YabuildFileType.LANGUAGE) return List.of();
        var script = YabuildScript.of(file);
        var token = script.tokenAt(offset);
        if (token == null) return List.of();
        PsiElement target = YabuildTaskNavigation.javaDeclaration(file, script, token, true);
        if (target == null && token.string()) {
            target = taskClass(file, script, token);
        }
        if (target != null) return List.of(new PsiElementDocumentationTarget(file.getProject(), target));
        String description = YabuildEditorSymbols.documentation(token.text(), script.taskBlock(offset));
        return description == null ? List.of() : List.of(new DslDocumentation(token.text(), description));
    }

    private static PsiElement taskClass(PsiFile file, YabuildScript script, YabuildScript.Token token) {
        for (var declaration : script.declarations()) {
            if (declaration.token().equals(token)) {
                return YabuildEditorSymbols.findClass(file, script, declaration.call().className(), true);
            }
        }
        if (!script.isTaskReference(token, token.start())) return null;
        var target = YabuildEditorSymbols.taskReference(file, script, token.value());
        if (target == null) return null;
        var targetFile = target.getContainingFile();
        var targetScript = YabuildScript.of(targetFile);
        var name = token.value();
        name = name.substring(name.lastIndexOf(':') + 1);
        for (var declaration : targetScript.declarations()) {
            if (declaration.name().equals(name)) {
                return YabuildEditorSymbols.findClass(targetFile, targetScript, declaration.call().className(), true);
            }
        }
        return null;
    }

    private record DslDocumentation(String name, String description) implements DocumentationTarget {
        @Override public @NotNull Pointer<? extends DocumentationTarget> createPointer() {
            return Pointer.hardPointer(this);
        }
        @Override public @NotNull TargetPresentation computePresentation() {
            return TargetPresentation.builder(name).presentation();
        }
        @Override public @NotNull DocumentationResult computeDocumentation() {
            return DocumentationResult.documentation(DocumentationMarkup.DEFINITION_START + StringUtil.escapeXmlEntities(name)
                    + DocumentationMarkup.DEFINITION_END + DocumentationMarkup.CONTENT_START
                    + StringUtil.escapeXmlEntities(description) + DocumentationMarkup.CONTENT_END);
        }
    }
}
