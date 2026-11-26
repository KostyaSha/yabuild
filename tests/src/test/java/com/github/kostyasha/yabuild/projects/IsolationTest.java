package com.github.kostyasha.yabuild.projects;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy;
import com.github.kostyasha.yabuild.api.isolation.ClassLoadingRequest;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IsolationTest {
    public static class FailingPlugin extends ModulePlugin {
        public FailingPlugin(String name, Module module) {
            super(name, module);
            if (Thread.currentThread().getContextClassLoader() != getClass().getClassLoader())
                throw new AssertionError("Unexpected context loader");
            throw new IllegalStateException("plugin construction failed");
        }
    }

    @Test
    void restoresTheCallingThreadWhenACustomPolicyPluginFails(@TempDir Path directory) {
        var caller = Thread.currentThread().getContextClassLoader();
        try (var project = new Project(directory.toFile())) {
            Module module = project.getModuleRegistry().getOrCreateModule("//");
            var policy = new ClassLoadingPolicy() {
                @Override public String getId() { return "private-plugin-v1"; }
                @Override public ClassLoader loader(ClassLoadingRequest request) {
                    assertThat(request.getModule()).isSameAs(module);
                    return request.isolatedLoader(request.getClasspath());
                }
            };
            assertThatThrownBy(() -> module.initPlugin(java.util.Map.of(
                    "pluginClass", FailingPlugin.class, "isolation", policy, "bindAs", "failed")))
                    .hasRootCauseMessage("plugin construction failed");
            assertThat(module.findModulePlugin("failed")).isNull();
            assertThat(Thread.currentThread().getContextClassLoader()).isSameAs(caller);
        }
    }

    @Test
    void loadsTheSameBuiltJarPrivatelyInTwoModules(@TestResources(subdir = "projects/built_plugin")
            @TempDir(factory = TempDirResourcesFactory.class) Path directory) throws Exception {
        try (var project = new Project(directory.toFile())) {
            project.loadProject();
            var registry = project.getModuleRegistry();
            var left = registry.getOrCreateModule("//left/common").findModulePlugin("example");
            var right = registry.getOrCreateModule("//right/common").findModulePlugin("example");
            assertThat(left.getClass()).isNotSameAs(right.getClass());
            var jar = registry.getTask("//producer:jar").file("plugin.jar").toURI().toURL();
            assertThat(left.getClass().getProtectionDomain().getCodeSource().getLocation())
                    .isEqualTo(jar);
        }
    }

    @Test
    void isolatesTasksAndPluginsAtTheirRegistrationScope(@TestResources(subdir = "projects/isolation")
            @TempDir(factory = TempDirResourcesFactory.class) Path directory) throws Exception {
        ClassLoader caller = Thread.currentThread().getContextClassLoader();
        try (var project = new Project(directory.toFile())) {
            project.loadProject();
            var registry = project.getModuleRegistry();
            Module root = registry.getOrCreateModule("//");
            Module child = registry.getOrCreateModule("//child");
            assertThat(project.getPlugins().get(0).getClass()).isNotSameAs(project.getPlugins().get(1).getClass());
            assertThat(root.findModulePlugin("first").getClass()).isNotSameAs(root.findModulePlugin("second").getClass());
            assertThat(child.findModulePlugin("first").getClass()).isSameAs(child.findModulePlugin("second").getClass())
                    .isNotSameAs(child.findModulePlugin("override").getClass());

            assertThat(root.getTask("first").getClass()).isNotSameAs(root.getTask("second").getClass());
            assertThat(root.getTask("shared").getClass()).isSameAs(root.getTaskInstance("shared").getTaskClass());
            assertThat(child.getTask("first").getClass()).isSameAs(child.getTask("second").getClass());
            project.startTask("//:first");
            project.startTask("//:second");
            assertThat(root.getTask("first").getOutput()).isEqualTo("1");
            assertThat(root.getTask("second").getOutput()).isEqualTo("1");
            project.startTask("//child:first");
            project.startTask("//child:second");
            assertThat(child.getTask("second").getOutput()).isEqualTo("2");
        }
        assertThat(Thread.currentThread().getContextClassLoader()).isSameAs(caller);

        try (var project = new Project(directory.toFile())) {
            project.loadProject();
            assertThat(project.startTask("//:first").getLastTask().getResult()).isEqualTo(TaskResult.UPTODATE);
        }
        Files.writeString(directory.resolve("yabuild_module.groovy"),
                "isolation = com.github.kostyasha.yabuild.api.isolation.IsolationMode.NONE\ninclude('registrations.groovy')\n");
        try (var project = new Project(directory.toFile())) {
            project.loadProject();
            assertThat(project.startTask("//:first").getLastTask().getResult()).isEqualTo(TaskResult.SUCCESS);
        }
    }
}
