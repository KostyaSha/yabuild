package com.github.kostyasha.yabuild.logging

import com.github.kostyasha.yabuild.api.ChangeStatus
import com.github.kostyasha.yabuild.api.TaskResult
import com.github.kostyasha.yabuild.dsl.TaskDeclaration
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.io.PrintStream

sealed interface BuildEvent {
    data class Progress(val task: String, val detail: String) : BuildEvent
    data class InputPrepared @JvmOverloads constructor(
        val task: String, val field: String, val status: ChangeStatus? = null, val reason: String? = null
    ) : BuildEvent {
        val text: String
            get() = "Prepared input '${this.field}'" + (status?.let { " — ${it.name}" } ?: "") +
                (reason?.let { ": $it" } ?: "")
    }
    data class Message @JvmOverloads constructor(
        val task: String?,
        val text: String,
        val isError: Boolean = false,
        val declaration: TaskDeclaration? = null
    ) : BuildEvent
    data class Finished(val task: String, val result: TaskResult) : BuildEvent
    data class Test(
        val task: String,
        val kind: Kind,
        val id: String? = null,
        val parentId: String? = null,
        val name: String? = null,
        val suite: Boolean = false,
        val durationMillis: Long? = null,
        val text: String? = null,
        val details: String? = null,
        val stderr: Boolean = false,
        val selector: String? = null
    ) : BuildEvent {
        enum class Kind { RUN_STARTED, RUN_FINISHED, STARTED, FINISHED, FAILED, SKIPPED, OUTPUT }
    }
}

/** Events may arrive concurrently from task workers and input preparation. */
fun interface BuildLogger {
    fun emit(event: BuildEvent)
    fun reportsInputs(): Boolean = false
    fun reportsTests(): Boolean = false
}

/** Adapts task and process output to complete UTF-8 lines before other tasks can interleave. */
fun logStream(logger: BuildLogger, task: String?): PrintStream {
    val output = object : OutputStream() {
        private val pending = ByteArrayOutputStream()

        override fun write(value: Int) {
            if (value == 10) sendLine() else pending.write(value)
        }

        override fun write(bytes: ByteArray, off: Int, len: Int) {
            var start = off
            for (i in off until off + len) {
                if (bytes[i] == 10.toByte()) {
                    pending.write(bytes, start, i - start)
                    sendLine()
                    start = i + 1
                }
            }
            pending.write(bytes, start, off + len - start)
        }

        private fun sendLine() {
            val line = pending.toString(Charsets.UTF_8).removeSuffix("\r")
            pending.reset()
            logger.emit(BuildEvent.Message(task, line))
        }

        override fun flush() {
            if (pending.size() > 0) sendLine()
        }

        override fun close() = flush()
    }
    return PrintStream(output, false, Charsets.UTF_8)
}
