package com.github.kostyasha.yabuild;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.io.InputProvider;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.commands.CLI;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;

public class InputDiagnosticsTest {
    @Task(version = 1)
    public static class InputTask extends AbstractTask {
        @Input public String label;
        @Input(required = false) public ProductsProvider files;
        @Input(required = false, serializable = false) public String privateInput;
        public String internalMarker;

        @Override public void doBuild() {
            throw new AssertionError("Invalid inputs reached the task");
        }
    }

    @Task(version = 1)
    public static class ProducerTask extends AbstractTask {
        @Output public Boolean out = false;

        @Override public void doBuild() {}
    }

    public static class SecretProvider implements InputProvider<String> {
        @Override public Object getProvider() { return this; }
        @Override public String get() { return "sensitive-fixture-value"; }
        @Override public void onTaskInitialize() {
            throw new IllegalArgumentException(get());
        }
    }

    @ParameterizedTest
    @CsvSource({
            "//app:badType, 1, Input 'label' expected java.lang.String, received false (java.lang.Boolean)",
            "//app:missing, 1, Input 'label' expected java.lang.String, received null. Required input was not set",
            "//app:explicitNull, 1, Input 'label' expected java.lang.String, received null. Configured input is null",
            "//app:unknownField, 1, Input 'typo' expected a declared @Input field, received \"unexpected\" (java.lang.String)",
            "//app:missingDirectory, 1, Input 'files' expected com.github.kostyasha.yabuild.api.io.ProductsProvider, received com.github.kostyasha.yabuild.api.io.ProductsBuilder",
            "//app:fromProducer, 1, Input 'label' expected java.lang.String, received false (java.lang.Boolean). Value came from task '//app:producer'",
            "//app:fromProducer, 4, Input 'label' expected java.lang.String, received false (java.lang.Boolean). Value came from task '//app:producer'",
            "//kotlin:badProducts, 1, Input 'files' expected com.github.kostyasha.yabuild.api.io.ProductsProvider, received [false (java.lang.Boolean)] (java.util.ArrayList)",
            "//app:privateInput, 1, Input 'privateInput' expected java.lang.String, received <redacted>"
    })
    void reportsInputContext(String task, int jobs, String expected, String received,
            @TestResources(subdir = "projects/input_diagnostics")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        var diagnostic = failure(project, task, jobs);
        assertThat(diagnostic.path("text").asText()).contains(expected + ", " + received);
        assertThat(diagnostic.at("/declaration/line").asInt()).isPositive();
        if (task.endsWith(":missingDirectory")) {
            assertThat(diagnostic.path("text").asText()).contains("NoSuchFileException", "missing-input-dir");
        }
        if (task.startsWith("//kotlin:")) {
            assertThat(diagnostic.at("/declaration/file").asText()).isEqualTo("kotlin/yabuild_module.kts");
            assertThat(diagnostic.path("text").asText()).contains("Can't expand class", "java.lang.Boolean");
        }
        if (task.endsWith(":fromProducer") && jobs > 1) {
            assertThat(Files.readString(project.resolve("build.log"))).contains("Preparing input 'label'");
        }
    }

    @Test
    void reportsInvalidTypedAssignmentDuringKotlinConfiguration(@TempDir Path project) throws Exception {
        Files.writeString(project.resolve("yabuild_module.kts"), """
                import com.github.kostyasha.yabuild.InputDiagnosticsTest.InputTask
                tasks {
                    register("broken", InputTask::class) {
                        InputTask::internalMarker setTo "wrong property"
                    }
                }
                """);
        var diagnostic = failure(project, "//:broken", 1);
        assertThat(diagnostic.path("text").asText()).contains(
                "Input 'internalMarker' expected a declared @Input field, received \"wrong property\" (java.lang.String)");
        assertThat(diagnostic.at("/declaration/file").asText()).isEqualTo("yabuild_module.kts");
    }

    @Test
    void reportsInvalidDependencyArgumentDuringGroovyConfiguration(@TempDir Path project) throws Exception {
        Files.writeString(project.resolve("yabuild_module.groovy"), """
                tasks.registerScripted('broken', [42]) {}
                """);
        var diagnostic = failure(project, "//:broken", 1);
        assertThat(diagnostic.path("text").asText()).contains(
                "Input 'depends' expected a task path, task reference, or list of dependencies, received 42 (java.lang.Integer)");
    }

    private static JsonNode failure(Path project, String task, int jobs) throws Exception {
        Path log = project.resolve("build.log");
        Path events = project.resolve("events.jsonl");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "--jobs", Integer.toString(jobs),
                "--log-file", log.toString(), "--events-file", events.toString(), task)).isNotZero();
        assertThat(Files.readString(log)).contains("[" + task + "]", "Input '")
                .doesNotContain("Invalid inputs reached the task", "sensitive-fixture-value");
        String records = Files.readString(events);
        assertThat(records).doesNotContain("sensitive-fixture-value");
        var failures = new ArrayList<JsonNode>();
        var json = new ObjectMapper();
        for (String line : records.lines().toList()) {
            var event = json.readTree(line);
            if (task.equals(event.path("task").asText()) && event.has("declaration")) {
                failures.add(event);
            }
        }
        assertThat(failures).hasSize(1);
        return failures.get(0);
    }
}
