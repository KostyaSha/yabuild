package com.github.kostyasha.yabuild.api;

import javax.annotation.Nullable;
import java.io.PrintStream;

public class IndentPrintStream extends PrintStream {
    private final String indent;

    public IndentPrintStream(PrintStream printStream, String indent) {
        super(printStream);
        this.indent = indent;
    }

    @Override
    public void println(@Nullable Object x) {
        super.print(indent);
        super.println(x);
    }

    @Override
    public void print(@Nullable Object obj) {
        super.print(indent);
        super.print(obj);
    }
}
