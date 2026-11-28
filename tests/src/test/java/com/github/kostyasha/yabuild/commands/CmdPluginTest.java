package com.github.kostyasha.yabuild.commands;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine.Command;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;

class CmdPluginTest {
    @Test
    @SuppressWarnings("deprecation")
    void loadsBothDescriptorNamesAndRegistersEachClassOnce(@TempDir Path classpath) throws Exception {
        var descriptors = Files.createDirectories(classpath.resolve("META-INF/yabuild"));
        var current = descriptors.resolve(CmdPlugin.class.getName());
        Files.writeString(current, CurrentCommand.class.getName() + "\n");
        Files.writeString(descriptors.resolve(YABuildCmd.class.getName()), LegacyCommand.class.getName() + "\n");

        var thread = Thread.currentThread();
        var previous = thread.getContextClassLoader();
        try (var loader = new URLClassLoader(new URL[]{classpath.toUri().toURL()}, previous)) {
            thread.setContextClassLoader(loader);
            assertThat(CLI.getCommandLine().execute("command-plugin-current")).isEqualTo(12);
            assertThat(CLI.getCommandLine().execute("command-plugin-legacy")).isEqualTo(23);

            Files.writeString(current, LegacyCommand.class.getName() + "\n", StandardOpenOption.APPEND);
            assertThat(CLI.getCommandLine().execute("command-plugin-legacy")).isEqualTo(23);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    @Command(name = "command-plugin-current")
    public static final class CurrentCommand implements CmdPlugin, Callable<Integer> {
        @Override
        public Integer call() {
            return 12;
        }
    }

    @SuppressWarnings("deprecation")
    @Command(name = "command-plugin-legacy")
    public static final class LegacyCommand implements YABuildCmd, Callable<Integer> {
        @Override
        public Integer call() {
            return 23;
        }
    }
}
