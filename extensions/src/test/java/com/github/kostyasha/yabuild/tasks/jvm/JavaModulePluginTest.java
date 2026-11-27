package com.github.kostyasha.yabuild.tasks.jvm;

import com.github.kostyasha.yabuild.commands.CLI;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.jar.JarFile;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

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
        assertThat(Files.readString(events)).contains("\"paths\":[\"//:build\",\"//:docs\",\"//:jar\",\"//:javac\","
                + "\"//:resources\",\"//:signJar\",\"//:test\",\"//:testJavac\",\"//:testResources\"]");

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

        assertThat(run(project, "build")).isZero();
    }

    @Test
    void runsTheTestBranchIndependentlyAndIncludesItInBuild(
            @TestResources(subdir = "projects/java_module_plugin_kotlin")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        Files.writeString(project.resolve("test.classpath"), Arrays.stream(classpath.split(Pattern.quote(File.pathSeparator)))
                .filter(entry -> !entry.isEmpty()).map(entry -> Path.of(entry).toAbsolutePath().toString())
                .collect(Collectors.joining(File.pathSeparator)));

        Path archive = project.resolve(".yabuild/jar/configured.jar");
        assertThat(run(project, "test")).isZero();
        assertThat(archive).doesNotExist();
        assertThat(project.resolve(".yabuild/testJavac/classes/LibraryTest.class")).exists();
        assertThat(project.resolve(".yabuild/testResources/resources/test-data.txt")).exists();

        var events = project.resolve("test-events.jsonl");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "-j", "3",
                "--events-file", events.toString(), "//:test")).isZero();
        assertThat(Files.readString(events)).contains("\"task\":\"//:test\",\"result\":\"UPTODATE\"")
                .doesNotContain("\"type\":\"test\"");

        assertThat(run(project, "build")).isZero();
        try (var jar = new JarFile(archive.toFile())) {
            assertThat(jar.getJarEntry("Library.class")).isNotNull();
            assertThat(jar.getJarEntry("LibraryTest.class")).isNull();
            assertThat(jar.getJarEntry("test-data.txt")).isNull();
        }

        var main = project.resolve("src/main/java/Library.java");
        var original = Files.readString(main);
        Files.writeString(main, original.replace("\"sample\"", "\"unexpected\""));
        assertThat(run(project, "test")).isNotZero();
        Files.writeString(main, original);
        assertThat(run(project, "test")).isZero();

        Files.delete(project.resolve("src/test/resources/test-data.txt"));
        assertThat(run(project, "jar")).isZero();
        assertThat(run(project, "build")).isNotZero();
        assertThat(project.resolve(".yabuild/testResources/resources/test-data.txt")).doesNotExist();
    }

    private int run(Path project, String task) {
        return CLI.getCommandLine().execute("build", "-p", project.toString(), "-j", "3", "//:" + task);
    }
}
