package com.github.kostyasha.yabuild.commands

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.logging.BuildConsoleAppender
import com.github.kostyasha.yabuild.logging.BuildLogger
import com.github.kostyasha.yabuild.utils.ExtensionFinder
import java.io.File
import picocli.CommandLine
import picocli.CommandLine.Command
import kotlin.system.exitProcess

@Command(
    subcommands = [BuildCmd::class, ListTasksCmd::class, GraphCmd::class, TaskStateCmd::class,
        PrepareTestCmd::class, TestClasspathsCmd::class, PrepareApplicationCmd::class, JvmClasspathsCmd::class],
    mixinStandardHelpOptions = true
)
open class CLI {
    companion object {
        @JvmStatic
        fun main(args: Array<String>) {
            exitProcess(commandLine.execute(*args))
        }

        @JvmStatic
        val commandLine: CommandLine
            get() {
                val cli = CommandLine(CLI())
                @Suppress("DEPRECATION")
                val commands = ExtensionFinder.findExtensions(CmdPlugin::class.java) +
                    ExtensionFinder.findExtensions(YABuildCmd::class.java)
                for (type in commands) {
                    try {
                        cli.addSubcommand(type.getAnnotation(Command::class.java).name, type.getDeclaredConstructor().newInstance())
                    } catch (e: ReflectiveOperationException) {
                        throw YABuildException(e)
                    }
                }
                return cli
            }
    }
}

internal fun <T> withLoadedProject(projectPath: String, logger: BuildLogger, query: (Project) -> T): T =
    BuildConsoleAppender.bind(logger).use {
        Project(File(projectPath).absoluteFile, logger).use { project ->
            try {
                project.loadProject()
                query(project)
            } finally {
                project.printStream.flush()
            }
        }
    }
