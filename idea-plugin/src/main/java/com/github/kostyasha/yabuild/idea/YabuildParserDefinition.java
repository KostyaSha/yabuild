package com.github.kostyasha.yabuild.idea;

import com.intellij.extapi.psi.PsiFileBase;
import com.intellij.lang.ASTNode;
import com.intellij.lang.ParserDefinition;
import com.intellij.lang.PsiParser;
import com.intellij.lexer.Lexer;
import com.intellij.openapi.fileTypes.FileType;
import com.intellij.openapi.project.Project;
import com.intellij.psi.FileViewProvider;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.tree.IFileElementType;
import com.intellij.psi.tree.TokenSet;
import org.jetbrains.annotations.NotNull;

public final class YabuildParserDefinition implements ParserDefinition {
    private static final IFileElementType FILE = new IFileElementType(YabuildFileType.LANGUAGE);

    @Override public @NotNull Lexer createLexer(Project project) { return new YabuildLexer(); }

    @Override
    public @NotNull PsiParser createParser(Project project) {
        // Script execution diagnoses Kotlin and Groovy syntax. The editor only needs a token tree.
        return (root, builder) -> {
            var file = builder.mark();
            while (!builder.eof()) builder.advanceLexer();
            file.done(root);
            return builder.getTreeBuilt();
        };
    }

    @Override public @NotNull IFileElementType getFileNodeType() { return FILE; }
    @Override public @NotNull TokenSet getCommentTokens() { return TokenSet.create(YabuildLexer.COMMENT); }
    @Override public @NotNull TokenSet getStringLiteralElements() { return TokenSet.create(YabuildLexer.STRING); }

    @Override
    public @NotNull PsiElement createElement(ASTNode node) {
        throw new IllegalArgumentException("Unexpected composite element " + node.getElementType());
    }

    @Override
    public @NotNull PsiFile createFile(@NotNull FileViewProvider provider) {
        return new PsiFileBase(provider, YabuildFileType.LANGUAGE) {
            @Override public @NotNull FileType getFileType() { return YabuildFileType.INSTANCE; }
        };
    }
}
