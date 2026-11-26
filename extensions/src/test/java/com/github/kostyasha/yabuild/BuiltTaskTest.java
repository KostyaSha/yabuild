package com.github.kostyasha.yabuild;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.logging.BuildEvent;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BuiltTaskTest {
    @Test
    void buildsAndLoadsTasksInBothLanguages(@TestResources(subdir = "projects/built_task")
            @TempDir(factory = TempDirResourcesFactory.class) Path directory) throws Exception {
        var events = new ConcurrentLinkedQueue<BuildEvent>();
        try (var project = new Project(directory.toFile(), events::add)) {
            project.loadProject();
            assertThat(events.stream().filter(e -> e instanceof BuildEvent.Finished f && f.getTask().equals("//tools:jar")).count()).isOne();
            var registry = project.getModuleRegistry();
            var first = project.startTask("//groovy-app:compile").getLastTask();
            assertThat(first.getOutput()).isEqualTo("hello groovy");
            var jar = registry.getTask("//tools:jar").file("tasks.jar").toURI().toURL();
            assertThat(first.getClass().getProtectionDomain().getCodeSource().getLocation()).isEqualTo(jar);
            assertThat(first.getClass()).isNotSameAs(registry.getTask("//groovy-app:another").getClass());

            var plan = project.startTask("//kotlin-app:private");
            assertThat(plan.getResult()).isEqualTo(TaskResult.SUCCESS);
            assertThat(plan.getLastTask().getOutput()).isEqualTo("hello private");
            var shared = registry.getTask("//kotlin-app:compile");
            assertThat(shared.getOutput()).isEqualTo("hello kotlin");
            assertThat(shared.getClass()).isSameAs(registry.getTask("//kotlin-app:shared").getClass())
                    .isNotSameAs(plan.getLastTask().getClass());
            assertThat(shared.getClass().getMethod("styleType").invoke(shared))
                    .isSameAs(plan.getLastTask().getClass().getMethod("styleType").invoke(plan.getLastTask()));
        }
        try (var project = new Project(directory.toFile())) {
            project.loadProject();
            assertThat(project.startTask("//groovy-app:compile").getLastTask().getResult())
                    .isEqualTo(TaskResult.UPTODATE);
        }
        Path script = directory.resolve("tools/yabuild_module.groovy");
        Files.writeString(script, Files.readString(script).replace("hello ", "welcome "));
        try (var project = new Project(directory.toFile())) {
            project.loadProject();
            var task = project.startTask("//groovy-app:compile").getLastTask();
            assertThat(task.getResult()).isEqualTo(TaskResult.SUCCESS);
            assertThat(task.getOutput()).isEqualTo("welcome groovy");
        }
    }

    @Test
    void reportsMissingEntryClassWithItsProducer(@TestResources(subdir = "projects/built_task")
            @TempDir(factory = TempDirResourcesFactory.class) Path directory) throws Exception {
        Files.writeString(directory.resolve("yabuild_project.groovy"), "includeModule('groovy-app')");
        Files.writeString(directory.resolve("groovy-app/yabuild_module.groovy"),
                "tasks.registerFromJar('compile', '//tools:jar', 'fixture.Missing')");
        try (var project = new Project(directory.toFile())) {
            assertThatThrownBy(project::loadProject).hasStackTraceContaining("fixture.Missing")
                    .hasStackTraceContaining("//tools:jar");
        }
    }
}
