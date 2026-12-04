package com.github.kostyasha.yabuild.idea;

import com.intellij.psi.PsiFile;
import com.intellij.psi.TokenType;
import com.intellij.psi.tree.IElementType;
import com.intellij.psi.util.CachedValueProvider;
import com.intellij.psi.util.CachedValuesManager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** The DSL constructs that editor features recognize inside a script. */
final class YabuildScript {
    static final String KOTLIN_PROJECT = "yabuild_project.kts";
    static final String KOTLIN_MODULE = "yabuild_module.kts";
    static final Set<String> REGISTRATIONS = Set.of("register", "registerFromJar", "registerScripted",
            "registerProductsScripted", "jvmJar", "fatJar", "jar");
    private static final Set<String> TASK_ARGUMENTS = Set.of("depends", "dependsOn", "task", "named", "modify");
    private static final Pattern ABSOLUTE_TASK = Pattern.compile("//[\\w./-]*:[\\w.-]+");

    record Token(String text, int start, int end, IElementType type) {
        boolean string() { return type == YabuildLexer.STRING; }

        String value() {
            if (!string()) return text;
            int quote = text.startsWith("\"\"\"") || text.startsWith("'''") ? 3 : 1;
            String marker = text.substring(0, quote);
            return text.substring(quote, text.length() >= quote * 2 && text.endsWith(marker) ? text.length() - quote : text.length());
        }
    }

    record Declaration(String name, Token token, Call call) {}

    final class Call {
        final Token name;
        final int open;
        int close = tokens.size();
        int blockBegin = -1;
        int blockEnd = Integer.MAX_VALUE;
        final List<Integer> commas = new ArrayList<>();

        Call(Token name, int open) {
            this.name = name;
            this.open = open;
        }

        String name() { return name.text(); }

        boolean containsArguments(int offset) {
            return tokens.get(open).end() <= offset && (close == tokens.size() || offset <= tokens.get(close).start());
        }

        int argumentIndex(int offset) {
            int index = 0;
            while (index < commas.size() && tokens.get(commas.get(index)).start() < offset) index++;
            return index;
        }

        Token argument(int index) {
            int start = index == 0 ? open + 1 : index <= commas.size() ? commas.get(index - 1) + 1 : close;
            return start < close && !tokens.get(start).text().equals(",") ? tokens.get(start) : null;
        }

        String className() {
            return switch (name()) {
                case "jvmJar" -> "JvmJarTask";
                case "fatJar" -> "FatJarTask";
                case "jar" -> "JarTask";
                case "registerScripted" -> "ScriptedTask";
                case "registerProductsScripted" -> "ProductsScriptedTask";
                case "register", "registerFromJar" -> {
                    Token argument = argument(name().equals("registerFromJar") ? 2 : 1);
                    yield argument == null ? null : argument.string() ? argument.value() : qualifiedName(argument);
                }
                default -> null;
            };
        }
    }

    private record Frame(String closer, Call call, Call owner) {}
    private final List<Token> tokens = new ArrayList<>();
    private final List<Call> calls = new ArrayList<>();

    static YabuildScript of(PsiFile file) {
        return CachedValuesManager.getCachedValue(file,
                () -> CachedValueProvider.Result.create(new YabuildScript(file.getText()), file));
    }

    static boolean isKotlinConfig(String name) {
        return KOTLIN_PROJECT.equals(name) || KOTLIN_MODULE.equals(name);
    }

    static boolean supports(PsiFile file) {
        return file != null && (file.getLanguage() == YabuildFileType.LANGUAGE || isKotlinConfig(file.getName()));
    }

    YabuildScript(String text) {
        var lexer = new YabuildLexer();
        lexer.start(text);
        while (lexer.getTokenType() != null) {
            IElementType type = lexer.getTokenType();
            if (type != TokenType.WHITE_SPACE && type != YabuildLexer.COMMENT) {
                tokens.add(new Token(lexer.getTokenText(), lexer.getTokenStart(), lexer.getTokenEnd(), type));
            }
            lexer.advance();
        }
        parseCalls();
    }

    private void parseCalls() {
        var stack = new ArrayDeque<Frame>();
        Call closed = null;
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            Token previous = i == 0 ? null : tokens.get(i - 1);
            Frame frame = stack.peek();
            String text = token.text();
            if (text.equals("(")) {
                Call call = previous != null && previous.type() == YabuildLexer.WORD ? new Call(previous, i) : null;
                if (call != null) calls.add(call);
                stack.push(new Frame(")", call, null));
            } else if (text.equals("{")) {
                if (closed != null) closed.blockBegin = token.end();
                stack.push(new Frame("}", null, closed));
            } else if (text.equals("[")) {
                stack.push(new Frame("]", null, null));
            } else if (text.equals(",") && frame != null && frame.call() != null) {
                frame.call().commas.add(i);
            }
            closed = null;
            if (frame != null && text.equals(frame.closer())) {
                stack.pop();
                if (frame.call() != null) {
                    closed = frame.call();
                    closed.close = i;
                }
                if (frame.owner() != null) frame.owner().blockEnd = token.start();
            }
        }
    }

    Token tokenAt(int offset) {
        for (Token token : tokens) {
            if (token.start() <= offset && offset < token.end()) return token;
            if (token.start() > offset) break;
        }
        return null;
    }

    boolean isTaskReference(Token token, int offset) {
        if (token != null && token.string() && ABSOLUTE_TASK.matcher(token.value()).matches()) return true;
        for (var call : calls) {
            if (call.containsArguments(offset)
                    && (TASK_ARGUMENTS.contains(call.name())
                    || (call.name().equals("registerFromJar") && call.argumentIndex(offset) == 1))) return true;
        }
        return false;
    }

    boolean isTaskClassArgument(int offset) {
        return calls.stream().anyMatch(call -> call.containsArguments(offset)
                && call.name().equals("register") && call.argumentIndex(offset) == 1);
    }

    Call taskBlock(int offset) {
        Call nearest = null;
        for (var call : calls) {
            if (REGISTRATIONS.contains(call.name()) && call.blockBegin >= 0
                    && call.blockBegin <= offset && offset <= call.blockEnd) nearest = call;
        }
        return nearest;
    }

    List<Declaration> declarations() {
        var result = new ArrayList<Declaration>();
        for (var call : calls) {
            var token = call.argument(0);
            if (REGISTRATIONS.contains(call.name()) && token != null && token.string()) {
                result.add(new Declaration(token.value(), token, call));
            }
        }
        return result;
    }

    String qualifiedName(Token token) {
        int index = tokens.indexOf(token);
        while (index >= 2 && tokens.get(index - 1).text().equals(".")
                && tokens.get(index - 2).type() == YabuildLexer.WORD) index -= 2;
        var name = new StringBuilder(tokens.get(index).text());
        while (index + 2 < tokens.size() && tokens.get(index + 1).text().equals(".")
                && tokens.get(index + 2).type() == YabuildLexer.WORD) {
            name.append('.').append(tokens.get(index + 2).text());
            index += 2;
        }
        return name.toString();
    }

    String importedName(String simpleName) {
        for (int i = 0; i + 1 < tokens.size(); i++) {
            if (!tokens.get(i).text().equals("import")) continue;
            String name = qualifiedName(tokens.get(i + 1));
            if (name.endsWith("." + simpleName)) return name;
        }
        return null;
    }
}
