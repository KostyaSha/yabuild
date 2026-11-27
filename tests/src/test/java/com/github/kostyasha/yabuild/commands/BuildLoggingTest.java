package com.github.kostyasha.yabuild.commands;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.logging.BuildEvent;
import com.github.kostyasha.yabuild.logging.ConsoleBuildLogger;
import com.github.kostyasha.yabuild.logging.ConsoleMode;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class BuildLoggingTest {
    @Test
    void autoUsesLiveRowsOnlyOnInteractiveTerminals() {
        assertThat(ConsoleMode.auto.interactive(true, null, "xterm")).isTrue();
        assertThat(ConsoleMode.auto.interactive(true, "true", "xterm")).isFalse();
        assertThat(ConsoleMode.auto.interactive(false, null, "xterm")).isFalse();
        assertThat(ConsoleMode.auto.interactive(true, null, "dumb")).isFalse();
    }

    @Test
    void redrawsOnlyActiveRowsAroundPersistentMessages() {
        var console = new StringWriter();
        var file = new StringWriter();
        try (var log = new ConsoleBuildLogger(console, true, file)) {
            log.emit(new BuildEvent.Progress("//:a", "10%"));
            log.emit(new BuildEvent.Progress("//:b", "20%"));
            console.getBuffer().setLength(0);
            log.emit(new BuildEvent.Progress("//:a", "90%"));
            assertThat(console.toString()).contains("\033[1A", "\033[36m> Executing //:a 90%\033[0m", "//:b 20%").doesNotContain("10%");
            console.getBuffer().setLength(0);
            log.emit(new BuildEvent.Message("//:b", "\033[31mhello\033[0m"));
            assertThat(console.toString()).contains("[//:b] hello\n", "//:a 90%", "//:b 20%");
            console.getBuffer().setLength(0);
            log.emit(new BuildEvent.Finished("//:a", TaskResult.SUCCESS));
            assertThat(console.toString()).contains("\033[32m//:a SUCCESS\033[0m\n", "//:b 20%").doesNotContain("90%");
            log.emit(new BuildEvent.Finished("//:b", TaskResult.UPTODATE));
            assertThat(console.toString()).contains("\033[36m//:b UPTODATE\033[0m\n");
        }
        assertThat(file.toString().lines()).containsExactly("> Executing //:a 10%", "> Executing //:b 20%",
                "> Executing //:a 90%", "[//:b] hello", "//:a SUCCESS", "//:b UPTODATE");
    }

    @Test
    @ResourceLock(Resources.SYSTEM_OUT)
    void cliMirrorsParallelOutputToPlainFile(@TestResources(subdir = "fixtures/parallel_interleaving")
                                             @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        Path file = project.resolve("build.log");
        Files.writeString(file, "previous build\n");
        String rich = run(project, file, "rich", "consumer", 0);
        assertThat(rich).contains("\033[1A", "//:fast waiting for peer", "//:slow waiting for peer");
        String first = Files.readString(file);
        assertThat(first).startsWith("previous build\n").doesNotContain("\033", "\r")
                .contains("[//:fast] fast fragment complete", "[//:slow] slow fragment complete",
                        "Prepared input 'localValue'", "//:consumer SUCCESS", "No saved task state.")
                .containsPattern("Project load time: \\d+ ms\\nRunning task:");
        String plain = run(project, file, "plain", "consumer", 0);
        assertThat(plain).doesNotContain("\033", "\r").contains("//:consumer UPTODATE");
        assertThat(Files.readString(file)).isEqualTo(first + plain);
    }

    @Test
    void reportsProjectLoadTimeBeforeTaskExecutionInBuildEvents(@TempDir Path project) throws Exception {
        Files.writeString(project.resolve("yabuild_module.groovy"), "tasks.registerScripted('example') {}\n");
        var events = project.resolve("build.jsonl");
        assertThat(CLI.getCommandLine().execute("build", "--events-file", events.toString(), "-p",
                project.toString(), "//:example")).isZero();

        var mapper = new ObjectMapper();
        var records = Files.readAllLines(events);
        int loadEvent = -1;
        int progressEvent = -1;
        for (int index = 0; index < records.size(); index++) {
            var record = mapper.readTree(records.get(index));
            if (record.path("text").asText().matches("Project load time: \\d+ ms")) {
                assertThat(record.path("type").asText()).isEqualTo("message");
                assertThat(record.path("task").isNull()).isTrue();
                loadEvent = index;
            }
            if (progressEvent < 0 && record.path("type").asText().equals("progress")) progressEvent = index;
        }
        assertThat(loadEvent).isBetween(1, progressEvent - 1);
    }

    @Test
    @ResourceLock(Resources.SYSTEM_OUT)
    void fileContainsTaskFailureAndUnterminatedOutput(@TempDir Path project) throws Exception {
        Files.writeString(project.resolve("yabuild_module.groovy"), """
                tasks.registerScripted("broken") {
                    log("partial")
                    throw new IllegalStateException("broken input")
                }
                """);
        Path file = project.resolve("failed.log");
        String diagnostic = "[//:broken] Failed (declared at yabuild_module.groovy:1): java.lang.IllegalStateException: broken input";
        String rich = run(project, file, "rich", "broken", 1);
        assertThat(rich).contains("\033[31m" + diagnostic + "\033[0m\n", "\033[31m//:broken FAIL\033[0m\n",
                "\033[31mBuild failed!\033[0m\n");
        assertThat(Files.readString(file)).contains("[//:broken] partial", diagnostic, "//:broken FAIL", "Build failed!")
                .doesNotContain("\033", "\r");
        assertThat(run(project, file, "plain", "broken", 1)).contains(diagnostic).doesNotContain("\033", "\r");
    }

    @Test
    void reportsInputStatusAndOnlyTheFirstChangedFileInThePreparedLine(@TempDir Path project) throws Exception {
        Files.writeString(project.resolve("yabuild_module.groovy"), """
                import com.github.kostyasha.yabuild.api.AbstractTask
                import com.github.kostyasha.yabuild.api.Input
                import com.github.kostyasha.yabuild.api.io.ProductsProvider
                import com.github.kostyasha.yabuild.dsl.Task

                @Task(version = 1)
                class Consumer extends AbstractTask {
                    @Input ProductsProvider files
                    void doBuild() {}
                }
                tasks.register('consumer', Consumer) {
                    files = productsBuilder().includeDir('first').includeDir('second')
                }
                """);
        var first = Files.createDirectory(project.resolve("first")).resolve("first.txt");
        var second = Files.createDirectory(project.resolve("second")).resolve("second.txt");
        Files.writeString(first, "before");
        Files.writeString(second, "before");
        assertThat(preparedInput(project).path("status").asText()).isEqualTo("NEW");
        var unchanged = preparedInput(project);
        assertThat(unchanged.path("text").asText()).isEqualTo("Prepared input 'files' — UPTODATE");
        assertThat(unchanged.has("reason")).isFalse();

        Files.writeString(first, "after");
        Files.writeString(second, "after");
        var changed = preparedInput(project);
        assertThat(changed.path("status").asText()).isEqualTo("CHANGED");
        assertThat(changed.path("reason").asText()).isEqualTo("contents changed for 'first.txt'");
        assertThat(changed.path("text").asText()).isEqualTo("Prepared input 'files' — CHANGED: contents changed for 'first.txt'");
    }

    private static JsonNode preparedInput(Path project) throws Exception {
        var events = project.resolve("inputs.jsonl");
        assertThat(CLI.getCommandLine().execute("build", "--events-file", events.toString(), "-p",
                project.toString(), "//:consumer")).isZero();
        var mapper = new ObjectMapper();
        for (String line : Files.readAllLines(events)) {
            var record = mapper.readTree(line);
            if (record.path("type").asText().equals("inputPrepared")
                    && record.path("field").asText().equals("files")) return record;
        }
        throw new AssertionError("No prepared input event for files");
    }

    private static String run(Path project, Path file, String mode, String task, int exitCode) {
        var bytes = new ByteArrayOutputStream();
        PrintStream previous = System.out;
        try (var out = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(out);
            assertThat(CLI.getCommandLine().execute("build", "-j", "2", "--explain", "--console", mode,
                    "--log-file", file.toString(), "-p", project.toString(), "//:" + task))
                    .as(bytes.toString(StandardCharsets.UTF_8)).isEqualTo(exitCode);
        } finally {
            System.setOut(previous);
        }
        return bytes.toString(StandardCharsets.UTF_8);
    }
}
