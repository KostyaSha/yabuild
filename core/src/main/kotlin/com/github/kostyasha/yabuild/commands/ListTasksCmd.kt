package com.github.kostyasha.yabuild.commands

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.module.SourceScope
import com.github.kostyasha.yabuild.dsl.TaskDeclaration
import com.github.kostyasha.yabuild.logging.BuildConsoleAppender
import com.github.kostyasha.yabuild.logging.BuildEventWriter
import com.github.kostyasha.yabuild.logging.BuildLogger
import com.github.kostyasha.yabuild.logging.ConsoleBuildLogger
import java.io.File
import java.io.OutputStreamWriter
import java.nio.file.Files
import java.nio.file.Path
import picocli.CommandLine

@CommandLine.Command(name = "list", mixinStandardHelpOptions = true, description = ["List tasks"])
open class ListTasksCmd : Runnable {
    @CommandLine.Option(names = ["-p", "--projectPath"], description = ["Project root"])
    private var projectPath = ""

    @CommandLine.Option(names = ["--events-file"], paramLabel = "PATH", description = ["Write the task list and diagnostics as UTF-8 JSON Lines"])
    private var eventsFile: Path? = null

    @CommandLine.Spec
    private lateinit var spec: CommandLine.Model.CommandSpec

    override fun run() {
        val path = eventsFile
        if (path == null) {
            ConsoleBuildLogger(OutputStreamWriter(System.err, Charsets.UTF_8), false).use { logger ->
                configuration(logger).tasks.keys.forEach(spec.commandLine().out::println)
            }
        } else {
            Files.newBufferedWriter(path).use { stream ->
                val events = BuildEventWriter(stream)
                val configuration = configuration(events)
                events.tasks(configuration.tasks, configuration.sourceScopes)
            }
        }
    }

    private data class Configuration(
        val tasks: Map<String, TaskDeclaration?>,
        val sourceScopes: Map<String, Collection<SourceScope>>
    )

    private fun configuration(logger: BuildLogger): Configuration = BuildConsoleAppender.bind(logger).use {
        val project = Project(File(projectPath).absoluteFile, logger)
        try {
            project.loadProject()
            val scopes = project.moduleRegistry.allModules.toSortedMap()
                .mapValues { it.value.sourceScopes.values }
                .filterValues { it.isNotEmpty() }
            Configuration(project.taskDeclarations(), scopes)
        } finally {
            project.printStream.flush()
            project.close()
        }
    }
}

internal fun Project.taskDeclarations(): Map<String, TaskDeclaration?> =
    mGraph.graph.vertexSet().map { it.fullPath }.sorted()
        .associateWith { moduleRegistry.getTaskInstance(it).declaration }
