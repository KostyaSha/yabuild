package com.github.kostyasha.yabuild.commands;

import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class BuildCmdTest {
    @Test
    void successfulExitForUpToDateTask(@TestResources(subdir = "projects/include")
                                       @TempDir(factory = TempDirResourcesFactory.class) Path project) {
        String[] args = {"build", "-p", project.toString(), "//:mytask"};
        assertThat(CLI.getCommandLine().execute(args)).isZero();
        assertThat(CLI.getCommandLine().execute(args)).isZero();
    }

    @Test
    void failedTaskReturnsFailure(@TempDir Path project) throws IOException {
        Files.writeString(project.resolve("yabuild_module.groovy"), """
                tasks.registerScripted("broken") { throw new IllegalStateException("task failed") }
                """);
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:broken")).isOne();
    }
}
