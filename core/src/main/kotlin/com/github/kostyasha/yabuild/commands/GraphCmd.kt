package com.github.kostyasha.yabuild.commands

import com.github.kostyasha.yabuild.logging.ConsoleBuildLogger
import picocli.CommandLine

@CommandLine.Command(name = "graph", mixinStandardHelpOptions = true, description = ["Show a task's dependency tree"])
open class GraphCmd : Runnable {
    @CommandLine.Parameters(arity = "1", paramLabel = "TASK", description = ["Full path of a task"])
    private lateinit var taskPath: String

    @CommandLine.Option(names = ["-p", "--projectPath"], description = ["Project root"])
    private var projectPath = ""

    @CommandLine.Spec
    private lateinit var spec: CommandLine.Model.CommandSpec

    override fun run() {
        val command = spec.commandLine()
        ConsoleBuildLogger(command.err, false).use { logger ->
            withLoadedProject(projectPath, logger) { project ->
                val graph = project.mGraph
                val root = graph.graph.vertexSet().firstOrNull { it.fullPath == taskPath }
                    ?: throw CommandLine.ParameterException(command, "Unknown task: $taskPath")
                graph.printDependencyTree(root, command.out)
            }
        }
    }
}
