package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.commands.CLI;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;

class FileTaskDslTest {
    @ParameterizedTest
    @ValueSource(strings = {"kotlin", "groovy"})
    void copiesTheArchiveProducedByADependentTask(String module,
            @TestResources(subdir = "projects/file_tasks")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        Path root = project.resolve(module);
        Path docs = Files.createDirectory(root.resolve("docs"));
        Files.writeString(docs.resolve("guide.txt"), "Sample documentation");

        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//" + module + ":dist")).isZero();

        assertArchive(root.resolve("output/guide.zip"), "Sample documentation");
    }

    @Test
    void fingerprintsDeclaredFilesAtBuildTime(
            @TestResources(subdir = "projects/file_tasks")
            @TempDir(factory = TempDirResourcesFactory.class) Path directory) throws Exception {
        Path docs = Files.createDirectory(directory.resolve("kotlin/docs"));
        Path guide = Files.writeString(docs.resolve("guide.txt"), "first revision");
        try (var project = new Project(directory.toFile())) {
            project.loadProject();
            String path = "//kotlin:archive";
            var taskSpec = project.getModuleRegistry().getTaskInstance(path).getTaskSpec();
            var configuredSources = (List<?>) taskSpec.getOtherProperties().get("from");
            assertThat(((Product) configuredSources.get(0)).getDigestHex()).isNull();

            var first = project.startTask(path);
            assertThat(first.getResult()).isEqualTo(TaskResult.SUCCESS);
            Path archive = ((Product) first.getLastTask().getOutput()).getSrcFile().toPath();
            assertArchive(archive, "first revision");
            assertThat(project.startTask(path).getResult()).isEqualTo(TaskResult.UPTODATE);

            var modified = Files.getLastModifiedTime(guide);
            Files.writeString(guide, "a longer revision");
            Files.setLastModifiedTime(guide, modified);
            assertThat(project.startTask(path).getResult()).isEqualTo(TaskResult.SUCCESS);
            assertArchive(archive, "a longer revision");
        }
    }

    private static void assertArchive(Path archive, String content) throws Exception {
        assertThat(archive).isRegularFile();
        try (var zip = new ZipFile(archive.toFile())) {
            assertThat(zip.size()).isEqualTo(1);
            try (var entry = zip.getInputStream(zip.getEntry("guide.txt"))) {
                assertThat(new String(entry.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo(content);
            }
        }
    }
}
