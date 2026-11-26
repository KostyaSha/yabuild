package com.github.kostyasha.yabuild.plugins.groovy_config;

import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import com.github.kostyasha.yabuild.api.Project;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class GroovyConfigModulePluginTest {

    @Test
    @ResourceLock(Resources.SYSTEM_PROPERTIES)
    void bindsUserConfigToTask(@TestResources(subdir = "plugins/groovy_config")
                               @TempDir(factory = TempDirResourcesFactory.class) Path tempDir) throws IOException {
        Path configDir = Files.createDirectories(tempDir.resolve(".yabuild"));
        Files.writeString(configDir.resolve("yabuild.user.groovy"), """
                nexus_credentials {
                    user = 'fixture-user'
                    password = 'fixture-password'
                }
                """);
        String home = System.setProperty("user.home", tempDir.toString());
        try {
            Project project = new Project(tempDir.toFile());
            project.loadProject();
            assertThat(project.getModuleRegistry().getTaskInstance("//:gems").getTaskSpec().getOtherProperties())
                    .containsEntry("user", "fixture-user")
                    .containsEntry("password", "fixture-password");
        } finally {
            System.setProperty("user.home", home);
        }
    }
}
