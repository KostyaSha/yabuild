package com.github.kostyasha.yabuild.commands;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.build.BuildPlan;
import com.github.kostyasha.yabuild.build.ParallelBuildPlanExecutor;
import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class ProjectLifecycleTest {
    @Test
    void reportsSuccessfulAndFailedPlans(@TempDir Path directory) throws Exception {
        Files.writeString(directory.resolve("yabuild_module.groovy"), """
                tasks.registerScripted("success") {}
                tasks.registerScripted("failure") { throw new IllegalStateException("failed") }
                """);
        try (var project = new Project(directory.toFile())) {
            project.setDebug(false);
            project.loadProject();
            var events = new ArrayList<String>();
            project.getPlugins().add(new ProjectPlugin(project) {
                @Override public void apply(Module module) {}

                @Override public void buildStarted(BuildPlan plan) {
                    events.add("start " + plan.getLastTask().getFullPath());
                }

                @Override public void buildFinished(BuildPlan plan, Throwable failure) {
                    assertThat(plan.isEnded()).isTrue();
                    events.add("finish " + plan.getResult());
                }
            });
            assertThat(project.executeTask("//:success").getResult()).isEqualTo(TaskResult.SUCCESS);
            project.setBuildPlanExecutor(new ParallelBuildPlanExecutor(project.getTaskExecutor(), 2));
            assertThat(project.executeTask("//:failure").getResult()).isEqualTo(TaskResult.FAIL);
            assertThat(events).containsExactly("start //:success", "finish SUCCESS", "start //:failure", "finish FAIL");
        }
    }
}
