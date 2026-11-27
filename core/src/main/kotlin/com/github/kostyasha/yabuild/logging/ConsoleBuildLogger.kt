package com.github.kostyasha.yabuild.logging

import com.github.kostyasha.yabuild.api.TaskResult
import java.io.Writer

enum class ConsoleMode {
    auto, rich, plain;

    fun interactive(tty: Boolean, ci: String?, term: String?): Boolean = when (this) {
        rich -> true
        plain -> false
        auto -> tty && (ci.isNullOrBlank() || ci.equals("false", ignoreCase = true)) && term != "dumb"
    }
}

/** Writers belong to the caller. File and console see events in the same order. */
class ConsoleBuildLogger @JvmOverloads constructor(
    private val console: Writer,
    private val interactive: Boolean,
    private val file: Writer? = null,
    private val maxRows: Int = (System.getenv("LINES")?.toIntOrNull() ?: 24).coerceAtLeast(2) - 1
) : BuildLogger, AutoCloseable {
    init {
        require(maxRows > 0) { "maxRows must be positive" }
    }

    private val active = linkedMapOf<String, String>()
    private var drawn = 0

    @Synchronized
    override fun emit(event: BuildEvent) {
        if (event is BuildEvent.Test && event.kind != BuildEvent.Test.Kind.OUTPUT) return
        if (interactive) clearRows()
        val line = when (event) {
            is BuildEvent.Progress -> "> Executing ${clean(event.task)} ${clean(event.detail)}".replace('\n', ' ')
            is BuildEvent.InputPrepared -> {
                active.remove(event.task)
                "[${clean(event.task)}] ${clean(event.text).replace('\n', ' ')}"
            }
            is BuildEvent.Message -> clean(event.text).lines().joinToString("\n") {
                if (event.task == null) it else "[${clean(event.task)}] $it"
            }
            is BuildEvent.Finished -> {
                active.remove(event.task)
                "${clean(event.task)} ${event.result.message}"
            }
            is BuildEvent.Test -> clean(requireNotNull(event.text)).removeSuffix("\n").lines()
                .joinToString("\n") { "[${clean(event.task)}] $it" }
        }
        file?.apply { write(line + "\n"); flush() }
        val rendered = if (interactive) colorLine(event, line) else line
        if (interactive && event is BuildEvent.Progress) active[event.task] = rendered
        else console.write(rendered + "\n")
        if (interactive) drawRows()
        console.flush()
    }

    private fun colorLine(event: BuildEvent, line: String): String {
        val color = when (event) {
            is BuildEvent.Progress -> CYAN
            is BuildEvent.Finished -> when (event.result) {
                TaskResult.FAIL -> RED
                TaskResult.SUCCESS -> GREEN
                TaskResult.UPTODATE -> CYAN
            }
            is BuildEvent.Message -> if (event.isError) RED else return line
            is BuildEvent.InputPrepared -> return line
            is BuildEvent.Test -> if (event.stderr) RED else return line
        }
        return "$color$line$RESET"
    }

    private fun clearRows() {
        if (drawn == 0) return
        console.write("\r\u001b[2K")
        repeat(drawn - 1) { console.write("\u001b[1A\r\u001b[2K") }
        drawn = 0
    }

    private fun drawRows() {
        if (active.isEmpty()) return
        val rows = if (active.size <= maxRows) active.values else
            active.values.take(maxRows - 1) + "… ${active.size - maxRows + 1} more active tasks"
        // Keep each task on one physical row, including on narrow terminals.
        console.write("\u001b[?7l" + rows.joinToString("\r\n") + "\u001b[?7h")
        drawn = rows.size
    }

    @Synchronized
    override fun close() {
        clearRows()
        active.clear()
        console.flush()
        file?.flush()
    }

    private fun clean(text: String): String =
        controls.replace(text.replace("\r\n", "\n").replace('\r', '\n'), "")

    private companion object {
        const val RED = "\u001b[31m"
        const val GREEN = "\u001b[32m"
        const val CYAN = "\u001b[36m"
        const val RESET = "\u001b[0m"
        val controls = Regex("""\x1b\][^\x07\x1b]*(?:\x07|\x1b\\)|\x1b\[[0-?]*[ -/]*[@-~]|[\x00-\x08\x0b-\x1f\x7f]""")
    }
}
