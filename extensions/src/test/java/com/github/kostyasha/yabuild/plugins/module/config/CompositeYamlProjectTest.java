package com.github.kostyasha.yabuild.plugins.module.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kostyasha.yabuild.commands.CLI;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class CompositeYamlProjectTest {
    @Test
    void buildsAProjectWithAnAliasAndItsNestedProjects(
            @TestResources(subdir = "projects/composite_yaml")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        var events = project.resolve("events.jsonl");
        var mapper = new ObjectMapper();
        assertThat(CLI.getCommandLine().execute("list", "-p", project.toString(), "--events-file", events.toString())).isZero();
        var records = Files.readAllLines(events);
        var listing = mapper.readTree(records.get(records.size() - 1));
        assertThat(listing.get("paths")).extracting(node -> node.asText())
                .containsExactly("//:all", "//library/aux:ready", "//library/extra:ready", "//library:write");
        var declaration = listing.get("declarations").get("//library:write");
        assertThat(declaration.get("file").asText()).isEqualTo("vendor/tools/tasks.yml");
        assertThat(declaration.get("line").asInt()).isEqualTo(5);
        assertThat(Path.of(listing.get("moduleDirectories").get("//library").asText()))
                .isEqualTo(project.resolve("vendor/tools").toAbsolutePath().normalize());
        assertThat(listing.get("moduleProjectRoots").get("//library/aux").asText()).isEqualTo("//library");
        assertThat(listing.get("moduleProjectRoots").get("//library/extra").asText()).isEqualTo("//library/extra");

        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "--jobs", "2", "//:all")).isZero();
        assertThat(project.resolve("vendor/tools/.yabuild/write/result.txt")).hasContent("from YAML");
        assertThat(project.resolve("vendor/tools/aux/.yabuild/ready/parameters.txt")).hasContent("from a YAML profile");
        assertThat(project.resolve("target/copied/result.txt")).hasContent("from YAML");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.resolve("vendor/tools").toString(), "//:write")).isZero();
    }

    @Test
    void rejectsAProjectInclusionCycle(@TempDir Path project) throws Exception {
        Files.writeString(project.resolve("yabuild_project.yaml"), "includeProjects: {cycle: .}\n");
        assertThat(CLI.getCommandLine().execute("list", "-p", project.toString())).isNotZero();
    }
}
