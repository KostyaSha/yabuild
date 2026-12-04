package com.github.kostyasha.yabuild.logging

import com.fasterxml.jackson.databind.ObjectMapper
import com.github.kostyasha.yabuild.api.module.SourceScope
import com.github.kostyasha.yabuild.dsl.TaskDeclaration
import java.io.Writer

/** One UTF-8 JSON record per line. Workers share one writer for the lifetime of a command. */
internal class BuildEventWriter(private val writer: Writer, private val additionalLogger: BuildLogger? = null) : BuildLogger {
    private val json = ObjectMapper()

    init {
        write(mapOf("type" to "protocol", "version" to 1))
    }

    fun tasks(
        tasks: Map<String, TaskDeclaration?>,
        sourceScopes: Map<String, Collection<SourceScope>>? = null,
        scriptClasspath: List<String>? = null,
        moduleDirectories: Map<String, String> = emptyMap(),
        moduleProjectRoots: Map<String, String> = emptyMap()
    ) {
        val declarations = tasks.mapNotNull { (path, source) -> location(source)?.let { path to it } }.toMap()
        write(buildMap {
            put("type", "tasks")
            put("paths", tasks.keys)
            put("declarations", declarations)
            if (sourceScopes != null) put("sourceScopes", sourceScopes)
            if (scriptClasspath != null) put("scriptClasspath", scriptClasspath)
            if (moduleDirectories.isNotEmpty()) put("moduleDirectories", moduleDirectories)
            if (moduleProjectRoots.isNotEmpty()) put("moduleProjectRoots", moduleProjectRoots)
        })
    }

    private fun location(source: TaskDeclaration?) = source?.line?.let {
        mapOf("file" to source.file.invariantSeparatorsPath, "line" to it)
    }

    override fun reportsTests() = true
    override fun reportsInputs() = true

    @Synchronized
    override fun emit(event: BuildEvent) {
        write(record(event))
        additionalLogger?.emit(event)
    }

    private fun record(event: BuildEvent) = when (event) {
        is BuildEvent.Progress -> mapOf("type" to "progress", "task" to event.task, "detail" to event.detail)
        is BuildEvent.InputPrepared -> mapOf(
            "type" to "inputPrepared", "task" to event.task, "field" to event.field,
            "status" to event.status?.name, "reason" to event.reason, "text" to event.text
        ).filterValues { it != null }
        is BuildEvent.Message -> buildMap<String, Any?> {
            put("type", "message")
            put("task", event.task)
            put("text", event.text)
            location(event.declaration)?.let { put("declaration", it) }
        }
        is BuildEvent.Finished -> mapOf("type" to "finished", "task" to event.task, "result" to event.result.name)
        is BuildEvent.Test -> mapOf(
            "type" to "test", "task" to event.task, "kind" to event.kind.name, "id" to event.id,
            "parentId" to event.parentId, "name" to event.name, "suite" to event.suite,
            "durationMillis" to event.durationMillis, "text" to event.text,
            "details" to event.details, "stderr" to event.stderr, "selector" to event.selector
        ).filterValues { it != null }
    }

    @Synchronized
    private fun write(record: Map<String, Any?>) {
        writer.write(json.writeValueAsString(record))
        writer.write("\n")
        writer.flush()
    }
}
