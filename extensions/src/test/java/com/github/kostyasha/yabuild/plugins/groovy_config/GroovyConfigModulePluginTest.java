package com.github.kostyasha.yabuild.plugins.groovy_config;

import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.build.BuildPlan;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

class GroovyConfigModulePluginTest {

    // TODO mock GemFetchTask
    @Test
    public void test(@TestResources(subdir = "plugins/groovy_config")
                         @TempDir(factory = TempDirResourcesFactory.class) Path tempDir) {
        Project project = new Project(tempDir.toFile());
        project.loadProject();

        BuildPlan buildPlan = project.startTask("//:gems");

    }
}
