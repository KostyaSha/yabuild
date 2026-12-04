package com.github.kostyasha.yabuild.commands;

import com.github.kostyasha.yabuild.api.Features;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

import static org.assertj.core.api.Assertions.assertThat;

class BuildCmdTest {
    @Test
    void jobsDefaultToAvailableProcessorsAndCanBeOverridden() {
        var cli = CLI.getCommandLine();
        var jobs = cli.getSubcommands().get("build").getCommandSpec().findOption("--jobs");

        cli.parseArgs("build", "//:mytask");
        assertThat(jobs.<Integer>getValue()).isEqualTo(Runtime.getRuntime().availableProcessors());

        int override = Runtime.getRuntime().availableProcessors() + 1;
        cli.parseArgs("build", "--jobs", Integer.toString(override), "//:mytask");
        assertThat(jobs.<Integer>getValue()).isEqualTo(override);
    }

    @Test
    void successfulExitForUpToDateTask(@TestResources(subdir = "projects/include")
                                       @TempDir(factory = TempDirResourcesFactory.class) Path project) {
        String[] args = {"build", "-p", project.toString(), "//:mytask"};
        assertThat(CLI.getCommandLine().execute(args)).isZero();
        assertThat(CLI.getCommandLine().execute(args)).isZero();
    }

    @Test
    void overridesInputsForOneBuildAndTracksTheirEffectiveValues(@TempDir Path project) throws IOException {
        Files.writeString(project.resolve("yabuild_module.groovy"), """
                import com.github.kostyasha.yabuild.api.AbstractTask
                import com.github.kostyasha.yabuild.api.Input
                import com.github.kostyasha.yabuild.dsl.Task

                @Task(version = 1)
                class ReportTask extends AbstractTask {
                    @Input String label
                    @Input int count
                    @Input boolean enabled

                    void doBuild() { file('report.txt').text = "$label:$count:$enabled" }
                }
                tasks.register('report', ReportTask) {
                    label = 'default'
                }
                """);
        var events = project.resolve("events.jsonl");
        var result = project.resolve(".yabuild/report/report.txt");
        String[] overridden = {"build", "-p", project.toString(), "--events-file", events.toString(),
                "--input", "//:report.label=custom=value", "--input", "//:report.count=3",
                "--input", "//:report.enabled=true", "//:report"};
        assertThat(CLI.getCommandLine().execute(overridden)).isZero();
        assertThat(result).hasContent("custom=value:3:true");
        assertThat(CLI.getCommandLine().execute(overridden)).isZero();
        assertThat(Files.readString(events)).contains("\"task\":\"//:report\",\"result\":\"UPTODATE\"");

        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:report")).isZero();
        assertThat(result).hasContent("default:0:false");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "--input",
                "//:report.enabled=invalid", "//:report")).isEqualTo(2);
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "--input",
                "//:report.notAnInput=value", "//:report")).isEqualTo(2);
    }

    @Test
    @ResourceLock(Resources.SYSTEM_OUT)
    void explainsTheBuildDecision(@TestResources(subdir = "projects/explain")
                                  @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        Path sources = Files.createDirectory(project.resolve("src"));
        Path original = Files.writeString(sources.resolve("a.txt"), "first");
        Path removed = Files.writeString(sources.resolve("old.txt"), "old");

        assertThat(buildReport(project, true)).contains("No saved task state.");
        assertThat(buildReport(project, true)).contains("Inputs and recorded output are up to date.");

        Files.writeString(original, "second");
        Files.delete(removed);
        Files.writeString(sources.resolve("new.txt"), "new");
        Path module = project.resolve("yabuild_module.groovy");
        Files.writeString(module, Files.readString(module).replace("debug", "release"));
        assertThat(buildReport(project, true))
                .contains("Input 'mode': value changed.",
                          "Input 'sources': contents changed for 'a.txt'.",
                          "Input 'sources': removed 'old.txt'.",
                          "Input 'sources': added 'new.txt'.");

        Files.writeString(module, Files.readString(module).replace("version = 1", "version = 2"));
        assertThat(buildReport(project, true)).contains("Task version changed from 1 to 2.");

        Files.delete(project.resolve(".yabuild/report/report.txt"));
        assertThat(buildReport(project, true)).contains("Output 'report.txt' is missing.");

        Files.writeString(original, "third");
        assertThat(buildReport(project, false)).contains("CHANGED").doesNotContain("Input 'sources'");
        assertThat(buildReport(project, true)).contains("Inputs and recorded output are up to date.");
    }

    private static String buildReport(Path project, boolean explain) {
        String[] args = explain
                ? new String[]{"build", "--explain", "-p", project.toString(), "//:report"}
                : new String[]{"build", "-p", project.toString(), "//:report"};
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream previous = System.out;
        try (PrintStream capture = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            assertThat(CLI.getCommandLine().execute(args)).isZero();
        } finally {
            System.setOut(previous);
        }
        return bytes.toString(StandardCharsets.UTF_8);
    }

    @Test
    @ResourceLock(Resources.SYSTEM_PROPERTIES)
    void appliesTheMtimePolicyToFilesFromAProductsBuilder(@TestResources(subdir = "projects/explain")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        var source = Files.writeString(Files.createDirectory(project.resolve("src")).resolve("input.txt"), "one");
        var mtime = FileTime.fromMillis(1_735_689_600_000L);
        Files.setLastModifiedTime(source, mtime);
        var events = project.resolve("events.jsonl");
        String[] args = {"build", "--events-file", events.toString(), "-p", project.toString(), "//:report"};
        String property = Features.IGNORE_MATCHING_MTIME.getPropertyName();
        String previous = System.getProperty(property);
        try {
            System.clearProperty(property);
            assertThat(CLI.getCommandLine().execute(args)).isZero();
            Files.writeString(source, "two");
            Files.setLastModifiedTime(source, mtime);
            assertThat(CLI.getCommandLine().execute(args)).isZero();
            assertThat(Files.readString(events)).contains("\"task\":\"//:report\",\"result\":\"UPTODATE\"");

            System.setProperty(property, "true");
            assertThat(CLI.getCommandLine().execute(args)).isZero();
            assertThat(Files.readString(events)).contains("\"task\":\"//:report\",\"result\":\"SUCCESS\"");
        } finally {
            if (previous == null) System.clearProperty(property);
            else System.setProperty(property, previous);
        }
    }

    @Test
    void failedTaskReturnsFailure(@TempDir Path project) throws IOException {
        Files.writeString(project.resolve("yabuild_module.groovy"), """
                tasks.registerScripted("broken") { throw new IllegalStateException("task failed") }
                """);
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:broken")).isOne();
    }
}
