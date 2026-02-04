package com.github.kostyasha.yabuild.commands;


import picocli.CommandLine;

@CommandLine.Command(name = "list",
//        mixinStandardHelpOptions = true,
        description = "List tasks")
public class ListTasksCmd implements Runnable {
    @Override
    public void run() {

    }
}
