package com.github.kostyasha.yabuild.commands

import picocli.CommandLine

@CommandLine.Command(name = "list", description = ["List tasks"])
open class ListTasksCmd : Runnable {
    override fun run() {
    }
}
