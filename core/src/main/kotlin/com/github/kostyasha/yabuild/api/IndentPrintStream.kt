package com.github.kostyasha.yabuild.api

import java.io.PrintStream

open class IndentPrintStream(printStream: PrintStream, indent: String?) : PrintStream(printStream) {
    private val indent: String?

    init {
        this.indent = indent
    }

    override fun println(x: Any?) {
        super.print(indent)
        super.println(x)
    }

    override fun print(obj: Any?) {
        super.print(indent)
        super.print(obj)
    }
}
