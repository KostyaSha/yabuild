package com.github.kostyasha.yabuild.commands;

import com.github.kostyasha.yabuild.exceptions.YABuildException;
import picocli.CommandLine;
import picocli.CommandLine.Command;

import java.lang.reflect.InvocationTargetException;
import java.util.Set;

import static com.github.kostyasha.yabuild.utils.ExtensionFinder.findExtensions;

@Command(
        subcommands = {
                BuildCmd.class,
                ListTasksCmd.class,
        },
        mixinStandardHelpOptions = true
)
public class CLI {
    public static void main(String... args) {
        CommandLine commandLine = getCommandLine();

        int exitCode = commandLine.execute(args);
        System.exit(exitCode);
    }

    public static CommandLine getCommandLine() {
        CLI cli = new CLI();
        CommandLine commandLine = new CommandLine(cli);

        Set<Class<? extends YABuildCmd>> commands = findExtensions(YABuildCmd.class);
        for (Class<?> command : commands) {
            Command annotation = command.getAnnotation(Command.class);
            String cmdName = annotation.name();
            try {
                Object cmd = command.getDeclaredConstructor().newInstance();
                commandLine.addSubcommand(cmdName, cmd);
            } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                     NoSuchMethodException e) {
                throw new YABuildException(e);
            }
        }

        return commandLine;
    }
}
