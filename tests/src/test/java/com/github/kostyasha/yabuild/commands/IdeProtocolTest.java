package com.github.kostyasha.yabuild.commands;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IdeProtocolTest {
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void listsModuleQualifiedTasksWithoutRunningThem(@TempDir Path root) throws IOException {
        Files.createDirectories(root.resolve("sub"));
        Files.writeString(root.resolve("yabuild_project.groovy"), "includeModule('sub')");
        String script = "tasks.registerScripted('item') { throw new AssertionError('must not run') }";
        Files.writeString(root.resolve("yabuild_module.groovy"), script);
        Files.writeString(root.resolve("sub/yabuild_module.groovy"), "include('shared.groovy')");
        Files.writeString(root.resolve("sub/shared.groovy"), """
                ['item', 'other'].each { name ->
                    tasks.registerScripted(name) { throw new AssertionError('must not run') }
                }
                """);
        Path file = root.resolve("events");
        assertThat(CLI.getCommandLine().execute("list", "-p", root.toString(), "--events-file", file.toString())).isZero();
        var records = records(file);
        assertThat(records.get(records.size() - 1)).isEqualTo(JSON.readTree("""
                {"type":"tasks","paths":["//:item","//sub:item","//sub:other"],"declarations":{
                  "//:item":{"file":"yabuild_module.groovy","line":1},
                  "//sub:item":{"file":"sub/shared.groovy","line":2},
                  "//sub:other":{"file":"sub/shared.groovy","line":2}}}
                """));
    }

    @Test
    void keepsParallelLogsAndResultsWithTheirTasks(@TestResources(subdir = "projects/parallel")
                @TempDir(factory = TempDirResourcesFactory.class) Path root) throws IOException {
        Path file = root.resolve("events");
        for (String consumerResult : List.of("SUCCESS", "UPTODATE")) {
            assertThat(CLI.getCommandLine().execute("build", "-p", root.toString(), "-j", "2",
                    "--events-file", file.toString(), "//:consumer")).isZero();
            var records = records(file);
            for (String worker : List.of("fast", "slow")) {
                assertThat(records).contains(JSON.valueToTree(java.util.Map.of(
                        "type", "message", "task", "//:" + worker, "text", worker + " fragment complete")));
            }
            assertThat(records).contains(JSON.valueToTree(java.util.Map.of(
                    "type", "finished", "task", "//:consumer", "result", consumerResult)));
        }
    }

    @Test
    void preservesEscapedTextAndReportsFailure(@TempDir Path root) throws IOException {
        Files.writeString(root.resolve("yabuild_module.groovy"), """
                tasks.registerScripted('broken') {
                    log('Привет "IDE"')
                    throw new IllegalStateException('failed')
                }
                """);
        Path file = root.resolve("events");
        assertThat(CLI.getCommandLine().execute("build", "-p", root.toString(),
                "--events-file", file.toString(), "//:broken")).isNotZero();
        assertThat(records(file)).contains(
                JSON.readTree("{\"type\":\"message\",\"task\":\"//:broken\",\"text\":\"Привет \\\"IDE\\\"\"}"),
                JSON.readTree("{\"type\":\"finished\",\"task\":\"//:broken\",\"result\":\"FAIL\"}"));
    }

    private List<JsonNode> records(Path file) throws IOException {
        var records = new ArrayList<JsonNode>();
        for (String line : Files.readAllLines(file)) records.add(JSON.readTree(line));
        assertThat(records.get(0)).isEqualTo(JSON.readTree("{\"type\":\"protocol\",\"version\":1}"));
        return records;
    }
}
