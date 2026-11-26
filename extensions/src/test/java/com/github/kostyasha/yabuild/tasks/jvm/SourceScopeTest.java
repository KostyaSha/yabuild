package com.github.kostyasha.yabuild.tasks.jvm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.commands.CLI;
import com.github.kostyasha.yabuild.tasks.idea.IdeaModule;
import com.github.kostyasha.yabuild.tasks.idea.IdeaModuleSource;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;

import static org.assertj.core.api.Assertions.assertThat;

class SourceScopeTest {
    @Test
    void usesNamedScopesForJarsAndIdea(
            @TestResources(subdir = "projects/source_scopes")
            @TempDir(factory = TempDirResourcesFactory.class) Path directory) throws Exception {
        try (var project = new Project(directory.toFile())) {
            project.loadProject();
            project.startTask("//:mainJar");
            project.startTask("//:checksJar");
            project.startTask("//:legacyJar");
            var layout = (IdeaModule) project.startTask("//:ideaLayout").getLastTask().getOutput();
            assertThat(layout.getSources()).anySatisfy(root -> {
                assertThat(root.getType()).isEqualTo(IdeaModuleSource.Type.SOURCES);
                assertThat(root.getStrings()).containsExactly("production/java", "production/kotlin");
            }).anySatisfy(root -> {
                assertThat(root.getType()).isEqualTo(IdeaModuleSource.Type.TESTS);
                assertThat(root.getStrings()).containsExactly("verification/java", "checks/java");
            }).anySatisfy(root -> {
                assertThat(root.getType()).isEqualTo(IdeaModuleSource.Type.TEST_RESOURCES);
                assertThat(root.getStrings()).containsExactly("checks/data");
            });
        }
        assertThat(entries(directory.resolve(".yabuild/mainJar/main.jar")))
                .contains("Main.class", "app.properties").doesNotContain("UnitCheck.class", "IntegrationCheck.class");
        assertThat(entries(directory.resolve(".yabuild/checksJar/checks.jar")))
                .contains("IntegrationCheck.class", "check.txt").doesNotContain("Main.class", "UnitCheck.class");
        assertThat(entries(directory.resolve(".yabuild/legacyJar/legacy.jar"))).containsExactly("app.properties");
        assertThat(entries(directory.resolve(".yabuild/legacyJar/legacy-src.jar"))).containsExactly("Main.java");

        var events = directory.resolve("sync.jsonl");
        assertThat(CLI.getCommandLine().execute("list", "-p", directory.toString(), "--events-file", events.toString()))
                .isZero();
        var lines = Files.readAllLines(events);
        var json = new ObjectMapper().readTree(lines.get(lines.size() - 1));
        assertThat(json.path("sourceScopes").path("//").get(2).path("kind").asText()).isEqualTo("TEST");
        assertThat(json.path("sourceScopes").path("//").get(2).path("java").get(0).asText()).isEqualTo("checks/java");
    }

    private static List<String> entries(Path path) throws Exception {
        try (var jar = new JarFile(path.toFile())) {
            return jar.stream().map(java.util.jar.JarEntry::getName).toList();
        }
    }
}
