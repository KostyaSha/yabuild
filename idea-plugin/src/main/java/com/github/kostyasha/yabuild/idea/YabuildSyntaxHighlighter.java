package com.github.kostyasha.yabuild.idea;

import com.intellij.lexer.Lexer;
import com.intellij.lexer.LexerBase;
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors;
import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.openapi.fileTypes.SyntaxHighlighter;
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase;
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.tree.IElementType;
import org.jetbrains.annotations.NotNull;

import java.util.Set;

public final class YabuildSyntaxHighlighter extends SyntaxHighlighterFactory {
    private static final IElementType KEYWORD = new IElementType("KEYWORD", YabuildFileType.LANGUAGE);
    private static final Set<String> KEYWORDS = Set.of("import", "package", "val", "var", "def", "class", "fun",
            "public", "private", "protected", "static", "final", "if", "else", "when", "for", "while",
            "new", "return", "true", "false", "null", "as", "in", "is", "throw", "try", "catch");

    @Override
    public @NotNull SyntaxHighlighter getSyntaxHighlighter(Project project, VirtualFile file) {
        return new SyntaxHighlighterBase() {
            @Override
            public @NotNull Lexer getHighlightingLexer() {
                var lexer = new YabuildLexer();
                return new LexerBase() {
                    @Override public void start(@NotNull CharSequence text, int from, int to, int state) {
                        lexer.start(text, from, to, state);
                    }
                    @Override public int getState() { return lexer.getState(); }
                    @Override public IElementType getTokenType() {
                        var token = lexer.getTokenType();
                        return token == YabuildLexer.WORD && KEYWORDS.contains(lexer.getTokenText()) ? KEYWORD : token;
                    }
                    @Override public int getTokenStart() { return lexer.getTokenStart(); }
                    @Override public int getTokenEnd() { return lexer.getTokenEnd(); }
                    @Override public void advance() { lexer.advance(); }
                    @Override public @NotNull CharSequence getBufferSequence() { return lexer.getBufferSequence(); }
                    @Override public int getBufferEnd() { return lexer.getBufferEnd(); }
                };
            }

            @Override
            public TextAttributesKey @NotNull [] getTokenHighlights(IElementType token) {
                if (token == KEYWORD) return pack(DefaultLanguageHighlighterColors.KEYWORD);
                if (token == YabuildLexer.STRING) return pack(DefaultLanguageHighlighterColors.STRING);
                if (token == YabuildLexer.COMMENT) return pack(DefaultLanguageHighlighterColors.LINE_COMMENT);
                if (token == YabuildLexer.NUMBER) return pack(DefaultLanguageHighlighterColors.NUMBER);
                return EMPTY;
            }
        };
    }
}
