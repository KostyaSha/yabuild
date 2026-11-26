package com.github.kostyasha.yabuild.commands

import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.utils.ExtensionFinder
import picocli.CommandLine
import picocli.CommandLine.Command
import kotlin.system.exitProcess

@Command(subcommands = [BuildCmd::class, ListTasksCmd::class], mixinStandardHelpOptions = true)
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
                for (type in ExtensionFinder.findExtensions(YABuildCmd::class.java)) {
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
