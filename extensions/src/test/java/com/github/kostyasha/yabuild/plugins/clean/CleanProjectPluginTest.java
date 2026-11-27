package com.github.kostyasha.yabuild.plugins.clean;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.build.ParallelBuildPlanExecutor;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class CleanProjectPluginTest {
    @Test
    void cleansOneModuleOrAllModulesIncludingTheProjectRoot(
            @TestResources(subdir = "projects/clean_plugin")
            @TempDir(factory = TempDirResourcesFactory.class) Path root) throws Exception {
        var rootCache = root.resolve(".yabuild");
        var firstCache = root.resolve("first/.yabuild");
        var secondCache = root.resolve("second/.yabuild");
        for (Path cache : new Path[]{rootCache, firstCache, secondCache}) {
            Files.createDirectories(cache);
            Files.writeString(cache.resolve("marker"), "cached");
        }
        var cli = Files.createDirectory(root.resolve("target")).resolve("cli.jar");
        Files.writeString(cli, "bootstrap artifact");

        try (var project = new Project(root.toFile())) {
            project.loadProject();
            assertThat(project.startTask("//first:clean").getResult()).isEqualTo(TaskResult.SUCCESS);
        }
        assertThat(firstCache).doesNotExist();
        assertThat(rootCache.resolve("marker")).exists();
        assertThat(secondCache.resolve("marker")).exists();

        Files.createDirectory(firstCache);
        try (var project = new Project(root.toFile())) {
            project.setBuildPlanExecutor(new ParallelBuildPlanExecutor(project.getTaskExecutor(), 2));
            project.loadProject();
            var plan = project.startTask("//:cleanAll");
            assertThat(plan.getResult()).isEqualTo(TaskResult.SUCCESS);
            assertThat(plan.getBuildOrder()).extracting(AbstractTask::getFullPath)
                    .containsExactlyInAnyOrder("//:clean", "//first:clean", "//second:clean", "//:cleanAll");
            assertThat(plan.getLastTask().getFullPath()).isEqualTo("//:cleanAll");
        }
        assertThat(rootCache).doesNotExist();
        assertThat(firstCache).doesNotExist();
        assertThat(secondCache).doesNotExist();
        assertThat(cli).hasContent("bootstrap artifact");
    }
}
