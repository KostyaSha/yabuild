package com.github.kostyasha.yabuild.tasks.jvm;

import com.github.kostyasha.yabuild.commands.CLI;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarFile;

import static org.assertj.core.api.Assertions.assertThat;

class JavaModulePluginTest {
    @Test
    void appliesAndConfiguresJavaFromKotlin(
            @TestResources(subdir = "projects/java_module_plugin_kotlin")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) {
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:jar")).isZero();
        assertThat(project.resolve(".yabuild/jar/configured.jar")).exists();
    }

    @Test
    void buildsSeparateStages(
            @TestResources(subdir = "projects/java_module_plugin")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        Path events = project.resolve("events.jsonl");
        assertThat(CLI.getCommandLine().execute("list", "-p", project.toString(), "--events-file", events.toString())).isZero();
        assertThat(Files.readString(events)).doesNotContain("\"type\":\"finished\"");
        assertThat(Files.readString(events)).contains("\"paths\":[\"//:docs\",\"//:jar\",\"//:javac\",\"//:resources\",\"//:signJar\"]");

        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "-j", "2", "//:jar")).isZero();
        Path output = project.resolve(".yabuild");
        Path archive = output.resolve("jar/sample.jar");
        assertThat(output.resolve("javac/classes/Hello.class")).exists();
        assertThat(output.resolve("resources/resources/sample.txt")).hasContent("Sample resource");
        try (var jar = new JarFile(archive.toFile())) {
            assertThat(jar.getJarEntry("Hello.class")).isNotNull();
            assertThat(jar.getJarEntry("sample.txt")).isNotNull();
            assertThat(jar.getManifest()).isNotNull();
        }
        assertThat(output.resolve("docs")).doesNotExist();
        assertThat(output.resolve("signJar")).doesNotExist();

        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "--events-file", events.toString(), "//:jar")).isZero();
        assertThat(Files.readString(events)).contains("\"task\":\"//:jar\",\"result\":\"UPTODATE\"");
        Files.delete(archive);
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:jar")).isZero();
        assertThat(archive).exists();

        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:docs")).isZero();
        assertThat(output.resolve("docs/javadoc/Hello.html")).exists();
    }
}
