package com.github.kostyasha.yabuild;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kostyasha.yabuild.api.AbstractTask;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class TaskFailureLocationTest {
    @Task(version = 1)
    public static class BrokenTask extends AbstractTask {
        @Override public void doBuild() {
            throw new IllegalStateException("archive missing");
        }
    }

    @Test
    void listsRunTargetsForBothIncludedScripts(@TestResources(subdir = "projects/failure_location")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        var events = project.resolve("tasks.jsonl");
        assertThat(CLI.getCommandLine().execute("list", "-p", project.toString(), "--events-file", events.toString())).isZero();
        var json = new ObjectMapper();
        var lines = Files.readAllLines(events);
        var tasks = json.readTree(lines.get(lines.size() - 1));
        assertThat(tasks.path("declarations")).isEqualTo(json.readTree("""
                {"//:brokenGroovy":{"file":"scripts/archive.groovy","line":2},
                 "//:brokenKotlin":{"file":"scripts/tasks.kts","line":6}}
                """));
    }

    @ParameterizedTest
    @CsvSource({
            "brokenGroovy, scripts/archive.groovy, 2, false",
            "brokenGroovy, scripts/archive.groovy, 2, true",
            "brokenKotlin, scripts/tasks.kts, 6, false",
            "brokenKotlin, scripts/tasks.kts, 6, true"
    })
    void reportsDeclarationInIncludedScript(String task, String file, int line, boolean parallel,
            @TestResources(subdir = "projects/failure_location")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        var log = project.resolve("build.log");
        var events = project.resolve("events.jsonl");
        var args = new ArrayList<>(List.of("build", "-p", project.toString(), "--console=plain",
                "--log-file", log.toString(), "--events-file", events.toString()));
        if (parallel) args.addAll(List.of("--jobs", "4"));
        args.add("//:" + task);

        assertThat(CLI.getCommandLine().execute(args.toArray(String[]::new))).isNotZero();
        String diagnostic = "Failed (declared at " + file + ":" + line + "): java.lang.IllegalStateException: archive missing";
        assertThat(Files.readAllLines(log)).contains("[//:" + task + "] " + diagnostic);
        var json = new ObjectMapper();
        var errors = new ArrayList<JsonNode>();
        for (String record : Files.readAllLines(events)) {
            var event = json.readTree(record);
            if (event.has("declaration")) errors.add(event);
        }
        assertThat(errors).singleElement().satisfies(error -> {
            assertThat(error.path("type").asText()).isEqualTo("message");
            assertThat(error.path("task").asText()).isEqualTo("//:" + task);
            assertThat(error.path("text").asText()).isEqualTo(diagnostic);
            assertThat(error.at("/declaration/file").asText()).isEqualTo(file);
            assertThat(error.at("/declaration/line").intValue()).isEqualTo(line);
        });
    }
}
