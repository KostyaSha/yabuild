package com.github.kostyasha.yabuild.commands

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.module.SourceScope
import com.github.kostyasha.yabuild.dsl.TaskDeclaration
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
                val scriptClasspath = System.getProperty("java.class.path").split(File.pathSeparator)
                    .map { File(it).absoluteFile.normalize().invariantSeparatorsPath }.distinct()
                events.tasks(configuration.tasks, configuration.sourceScopes, scriptClasspath,
                    configuration.moduleDirectories, configuration.moduleProjectRoots)
            }
        }
    }

    private data class Configuration(
        val tasks: Map<String, TaskDeclaration?>,
        val sourceScopes: Map<String, Collection<SourceScope>>,
        val moduleDirectories: Map<String, String>,
        val moduleProjectRoots: Map<String, String>
    )

    private fun configuration(logger: BuildLogger): Configuration =
        withLoadedProject(projectPath, logger) { project ->
            val scopes = project.moduleRegistry.allModules.toSortedMap()
                .mapValues { it.value.sourceScopes.values }
                .filterValues { it.isNotEmpty() }
            val projectRoots = project.moduleRegistry.allModules.toSortedMap()
                .mapValues { it.value.project.rootModulePath }
                .filterValues { it != "//" }
            Configuration(project.taskDeclarations(), scopes, project.moduleDirectories(), projectRoots)
        }
}

internal fun Project.taskDeclarations(): Map<String, TaskDeclaration?> =
    mGraph.graph.vertexSet().map { it.fullPath }.sorted()
        .associateWith { moduleRegistry.getTaskInstance(it).declaration }

internal fun Project.moduleDirectories(): Map<String, String> {
    val root = projectDir.absoluteFile.normalize()
    return moduleRegistry.allModules.toSortedMap().mapNotNull { (path, module) ->
        val directory = module.dir("").absoluteFile.normalize()
        if (directory == root.resolve(path.removePrefix("//")).normalize()) null
        else path to directory.invariantSeparatorsPath
    }.toMap()
}
