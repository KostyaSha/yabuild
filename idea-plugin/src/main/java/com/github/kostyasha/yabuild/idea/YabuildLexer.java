package com.github.kostyasha.yabuild.idea;

import com.intellij.lexer.LexerBase;
import com.intellij.psi.TokenType;
import com.intellij.psi.tree.IElementType;
import org.jetbrains.annotations.NotNull;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class YabuildLexer extends LexerBase {
    static final IElementType COMMENT = type("COMMENT");
    static final IElementType STRING = type("STRING");
    static final IElementType WORD = type("WORD");
    static final IElementType NUMBER = type("NUMBER");
    static final IElementType SYMBOL = type("SYMBOL");
    private static final Pattern TOKENS = Pattern.compile(
            "(\\s+)|(//[^\\r\\n]*|/\\*(?s:.*?)(?:\\*/|\\z))"
            + "|(\"\"\"(?s:.*?)(?:\"\"\"|\\z)|'''(?s:.*?)(?:'''|\\z)"
            + "|\"(?:\\\\.|[^\"\\\\\\r\\n])*\"?|'(?:\\\\.|[^'\\\\\\r\\n])*'?)"
            + "|([\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*|`[^`\\r\\n]*`?)"
            + "|(\\d[\\p{Alnum}_.]*)|(?s:.)");
    private static final IElementType[] TYPES = {TokenType.WHITE_SPACE, COMMENT, STRING, WORD, NUMBER};

    private CharSequence buffer;
    private Matcher matcher;
    private int start;
    private int end;
    private int limit;
    private IElementType token;

    private static IElementType type(String name) {
        return new IElementType(name, YabuildFileType.LANGUAGE);
    }

    @Override
    public void start(@NotNull CharSequence buffer, int startOffset, int endOffset, int initialState) {
        this.buffer = buffer;
        matcher = TOKENS.matcher(buffer);
        limit = endOffset;
        end = startOffset;
        advance();
    }

    @Override public int getState() { return 0; }
    @Override public IElementType getTokenType() { return token; }
    @Override public int getTokenStart() { return start; }
    @Override public int getTokenEnd() { return end; }
    @Override public @NotNull CharSequence getBufferSequence() { return buffer; }
    @Override public int getBufferEnd() { return limit; }

    @Override
    public void advance() {
        start = end;
        if (start == limit || !matcher.region(start, limit).lookingAt()) {
            token = null;
            return;
        }
        end = matcher.end();
        token = SYMBOL;
        for (int i = 0; i < TYPES.length; i++) {
            if (matcher.start(i + 1) != -1) {
                token = TYPES[i];
                break;
            }
        }
    }
}
