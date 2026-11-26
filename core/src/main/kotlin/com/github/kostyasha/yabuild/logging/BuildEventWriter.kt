package com.github.kostyasha.yabuild.logging

import com.fasterxml.jackson.databind.ObjectMapper
import java.io.Writer

/** One UTF-8 JSON record per line. Workers share one writer for the lifetime of a command. */
internal class BuildEventWriter(private val writer: Writer) : BuildLogger {
    private val json = ObjectMapper()

    init {
        write(mapOf("type" to "protocol", "version" to 1))
    }

    fun tasks(paths: List<String>) = write(mapOf("type" to "tasks", "paths" to paths))

    override fun emit(event: BuildEvent) = write(when (event) {
        is BuildEvent.Progress -> mapOf("type" to "progress", "task" to event.task, "detail" to event.detail)
        is BuildEvent.InputPrepared -> mapOf("type" to "inputPrepared", "task" to event.task, "field" to event.field)
        is BuildEvent.Message -> buildMap {
            put("type", "message")
            put("task", event.task)
            put("text", event.text)
            val source = event.declaration
            if (source?.line != null) {
                put("declaration", mapOf("file" to source.file.invariantSeparatorsPath, "line" to source.line))
            }
        }
        is BuildEvent.Finished -> mapOf("type" to "finished", "task" to event.task, "result" to event.result.name)
    })

    @Synchronized
    private fun write(record: Map<String, Any?>) {
        writer.write(json.writeValueAsString(record))
        writer.write("\n")
        writer.flush()
    }
}
