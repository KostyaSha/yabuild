package com.github.kostyasha.yabuild.tasks.jvm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class JUnitTaskTest {
    @Test
    void runsTestsWithResourcesAndFailsWhenNoTestsRemain(@TestResources(subdir = "projects/junit")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        writeClasspath(project);
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:test")).isZero();

        Files.writeString(project.resolve("src/test/java/ExampleTest.java"), "class Replacement {}");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:test")).isNotZero();
    }

    @Test
    void reportsEachTestsOutputAndOutcome(@TestResources(subdir = "projects/junit")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        writeClasspath(project);
        Files.writeString(project.resolve("src/test/java/ExampleTest.java"), """
                import org.junit.jupiter.api.Disabled;
                import org.junit.jupiter.api.Test;

                class ExampleTest {
                    @Test void passes() {
                        System.out.println("вывод [one]|");
                        System.out.println("second line");
                    }
                    @Test void fails() {
                        System.err.print("only in fails");
                        throw new AssertionError("test failure");
                    }
                    @Test @Disabled("skipped on purpose") void skipped() {}
                }
                """);
        var events = project.resolve("events.jsonl");
        var log = project.resolve("build.log");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(),
                "--events-file", events.toString(), "--log-file", log.toString(), "//:test")).isNotZero();
        var mapper = new ObjectMapper();
        Map<String, JsonNode> records = new HashMap<>();
        for (String line : Files.readAllLines(events)) {
            var record = mapper.readTree(line);
            if (!record.path("type").asText().equals("test")) continue;
            assertThat(record.path("task").asText()).isEqualTo("//:test");
            records.put(record.path("kind").asText() + ":" + record.path("name").asText(), record);
        }
        var output = records.get("OUTPUT:passes()");
        assertThat(output.path("text").asText()).contains("вывод [one]|", "second line");
        assertThat(output.path("stderr").asBoolean()).isFalse();
        var failedOutput = records.get("OUTPUT:fails()");
        var failure = records.get("FAILED:fails()");
        assertThat(failedOutput.path("stderr").asBoolean()).isTrue();
        assertThat(failedOutput.path("text").asText()).isEqualTo("only in fails");
        assertThat(failedOutput.path("id").asText()).isEqualTo(failure.path("id").asText())
                .isNotEqualTo(output.path("id").asText());
        assertThat(failure.path("details").asText()).contains("AssertionError: test failure", "ExampleTest.fails");
        assertThat(records.get("SKIPPED:skipped()").path("text").asText()).isEqualTo("skipped on purpose");
        assertThat(records.get("FINISHED:passes()").path("durationMillis").isNumber()).isTrue();
        assertThat(records).containsKeys("RUN_STARTED:", "RUN_FINISHED:");
        assertThat(Files.readString(log)).contains("only in fails", "вывод [one]|");
    }

    private static void writeClasspath(Path project) throws IOException {
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        Files.writeString(project.resolve("test.classpath"), Arrays.stream(classpath.split(Pattern.quote(File.pathSeparator)))
                .filter(entry -> !entry.isEmpty()).map(entry -> Path.of(entry).toAbsolutePath().toString())
                .collect(Collectors.joining(File.pathSeparator)));
    }
}
