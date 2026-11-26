package com.github.kostyasha.yabuild.tasks.jvm;

import com.github.kostyasha.yabuild.commands.CLI;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class JUnitTaskTest {
    @Test
    void runsTestsWithResourcesAndFailsWhenNoTestsRemain(@TestResources(subdir = "projects/junit")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        Files.writeString(project.resolve("test.classpath"), Arrays.stream(classpath.split(Pattern.quote(File.pathSeparator)))
                .filter(entry -> !entry.isEmpty()).map(entry -> Path.of(entry).toAbsolutePath().toString())
                .collect(Collectors.joining(File.pathSeparator)));
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:test")).isZero();

        Files.writeString(project.resolve("src/test/java/ExampleTest.java"), "class Replacement {}");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:test")).isNotZero();
    }
}
