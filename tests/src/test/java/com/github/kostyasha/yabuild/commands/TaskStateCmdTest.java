package com.github.kostyasha.yabuild.commands;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TaskStateCmdTest {
    @Test
    void reportsSavedValuesWithoutRunningTheTask(
            @TestResources(subdir = "projects/explain")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        var export = project.resolve("snapshot.json");
        var state = project.resolve(".yabuild/report/.state.bin");
        var sources = Files.createDirectory(project.resolve("src"));
        var source = Files.writeString(sources.resolve("source.txt"), "original");
        long sourceSize = Files.size(source);
        Files.setLastModifiedTime(source, FileTime.from(Instant.parse("2025-01-01T00:00:00.123456789Z")));
        var sourceTime = Files.getLastModifiedTime(source).toInstant();
        var mapper = new ObjectMapper();

        assertThat(snapshot(project, export)).isZero();
        assertThat(mapper.readTree(export.toFile()).path("saved").asBoolean()).isFalse();
        assertThat(state).doesNotExist();

        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:report")).isZero();
        byte[] storedState = Files.readAllBytes(state);
        Files.delete(source);
        var output = project.resolve(".yabuild/report/report.txt");
        long outputSize = Files.size(output);
        Files.delete(output);
        var module = project.resolve("yabuild_module.groovy");
        Files.writeString(module, Files.readString(module).replace("debug", "release"));

        assertThat(snapshot(project, export)).isZero();
        var report = mapper.readTree(export.toFile());
        assertThat(report.path("task").asText()).isEqualTo("//:report");
        assertThat(report.path("saved").asBoolean()).isTrue();
        assertThat(report.at("/inputs/mode").asText()).isEqualTo("debug");
        assertThat(report.at("/inputTypes/mode").asText()).isEqualTo("java.lang.String");
        assertThat(report.at("/inputs/sources/0/destination").asText()).isEqualTo("source.txt");
        assertThat(report.at("/inputs/sources/0/modifiedAt").asText()).isEqualTo(sourceTime.toString());
        assertThat(report.at("/inputs/sources/0/size").asLong()).isEqualTo(sourceSize);
        assertThat(report.at("/inputs/sources/0/digest").asText()).matches("[a-f0-9]{40}");
        assertThat(report.at("/output/0/destination").asText()).isEqualTo("report.txt");
        assertThat(report.at("/output/0/size").asLong()).isEqualTo(outputSize);
        assertThat(Files.readAllBytes(state)).containsExactly(storedState);
        assertThat(project.resolve(".yabuild/report/report.txt")).doesNotExist();
    }

    @Test
    void showsTaskReferencesAndTheirProductsWithoutBuilding(@TempDir Path project) throws Exception {
        Files.writeString(project.resolve("yabuild_module.groovy"), """
                import com.github.kostyasha.yabuild.api.AbstractTask
                import com.github.kostyasha.yabuild.api.Input
                import com.github.kostyasha.yabuild.api.Output
                import com.github.kostyasha.yabuild.api.io.Product
                import com.github.kostyasha.yabuild.api.io.ProductsProvider
                import com.github.kostyasha.yabuild.dsl.Task

                @Task(version = 1)
                class Producer extends AbstractTask {
                    @Output Product artifact
                    void doBuild() {
                        def output = file('library.txt')
                        output.text = getModule().file('content.txt').text
                        artifact = Product.newProduct(output).fingerprint()
                    }
                }
                @Task(version = 1)
                class Consumer extends AbstractTask {
                    @Input(taskPaths = true) List<String> producers
                    @Input ProductsProvider libraries
                    void doBuild() {}
                }
                def producer = tasks.register('producer', Producer)
                tasks.register('report', Consumer) {
                    depends 'producer'
                    producers = ['producer']
                    libraries = [producer]
                }
                """);
        var content = Files.writeString(project.resolve("content.txt"), "first");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:report")).isZero();
        Files.writeString(content, "second");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "--always-run", "//:producer")).isZero();

        var export = project.resolve("snapshot.json");
        assertThat(snapshot(project, export)).isZero();
        var report = new ObjectMapper().readTree(export.toFile());
        assertThat(report.at("/inputTypes/producers").asText()).isEqualTo("java.util.List<java.lang.String>");
        assertThat(report.at("/taskProducts/producers/tasks/0").asText()).isEqualTo("//:producer");
        assertThat(report.at("/taskProducts/producers/fromProducerState").asBoolean()).isTrue();
        assertThat(report.at("/taskProducts/libraries/tasks/0").asText()).isEqualTo("//:producer");
        assertThat(report.at("/taskProducts/libraries/fromProducerState").asBoolean()).isFalse();
        assertThat(report.at("/taskProducts/libraries/products/0/digest").asText())
                .matches("[a-f0-9]{40}").isEqualTo(report.at("/inputs/libraries/0/digest").asText());
        assertThat(report.at("/taskProducts/producers/products/0/digest").asText())
                .matches("[a-f0-9]{40}").isNotEqualTo(report.at("/inputs/libraries/0/digest").asText());
    }

    @Test
    void showsFieldsOfCustomSerializableOutputs(@TempDir Path project) throws Exception {
        Files.writeString(project.resolve("yabuild_module.groovy"), """
                import com.github.kostyasha.yabuild.api.AbstractTask
                import com.github.kostyasha.yabuild.api.Output
                import com.github.kostyasha.yabuild.dsl.Task

                class Payload implements Serializable {
                    String detail = 'saved'
                    transient String scratch = 'temporary'
                }

                @Task(version = 1)
                class Report extends AbstractTask {
                    @Output Payload payload
                    void doBuild() { payload = new Payload() }
                }

                tasks.register('report', Report)
                """);
        var export = project.resolve("snapshot.json");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:report")).isZero();
        assertThat(snapshot(project, export)).isZero();
        var output = new ObjectMapper().readTree(export.toFile()).path("output");
        assertThat(output.path("type").asText()).isEqualTo("Payload");
        assertThat(output.at("/fields/detail").asText()).isEqualTo("saved");
        assertThat(output.at("/fields/scratch").isMissingNode()).isTrue();
    }

    @Test
    void leavesUnreadableStateInPlace(
            @TestResources(subdir = "projects/explain")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        var state = project.resolve(".yabuild/report/.state.bin");
        Files.createDirectories(state.getParent());
        Files.writeString(state, "damaged state");
        var export = project.resolve("snapshot.json");

        assertThat(snapshot(project, export)).isNotZero();
        assertThat(state).hasContent("damaged state");
        assertThat(export).doesNotExist();
    }

    private static int snapshot(Path project, Path export) {
        return CLI.getCommandLine().execute("task-state", "-p", project.toString(),
                "--output-file", export.toString(), "//:report");
    }
}
