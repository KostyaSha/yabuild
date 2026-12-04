package com.github.kostyasha.yabuild.dsl

import java.io.File

/** Location of the registration call in a configuration file. */
data class TaskDeclaration(val file: File, val line: Int?) {
    override fun toString(): String =
        if (line == null) file.invariantSeparatorsPath else "${file.invariantSeparatorsPath}:$line"

    companion object {
        private data class Script(val file: File, val type: Class<*>? = null, val line: Int? = null)
        private val current = ThreadLocal<Script>()
        private val frames = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)

        /** An include temporarily replaces the declaring script on the module-loading thread. */
        @JvmStatic
        fun inScript(file: File, scriptClass: Class<*>, body: Runnable) {
            inSource(Script(file, type = scriptClass), body)
        }

        /** Configure a task from a declaration with a line provided by a parser. */
        @JvmStatic
        fun at(file: File, line: Int?, body: Runnable) {
            inSource(Script(file, line = line), body)
        }

        private fun inSource(script: Script, body: Runnable) {
            val previous = current.get()
            current.set(script)
            try {
                body.run()
            } finally {
                if (previous == null) current.remove() else current.set(previous)
            }
        }

        internal fun capture(projectDir: File): TaskDeclaration? {
            val script = current.get() ?: return null
            val line = script.line ?: script.type?.let(::scriptLine)
            val file = script.file.absoluteFile.normalize().relativeToOrSelf(projectDir.absoluteFile.normalize())
            return TaskDeclaration(file, line)
        }

        private fun scriptLine(type: Class<*>): Int? {
            val nestedPrefix = type.name + "$"
            return frames.walk { stack ->
                stack.filter { frame ->
                    frame.declaringClass == type ||
                        (frame.className.startsWith(nestedPrefix) && frame.declaringClass.classLoader == type.classLoader)
                }.map { it.lineNumber }.filter { it > 0 }.findFirst().orElse(null)
            }
        }
    }
}
