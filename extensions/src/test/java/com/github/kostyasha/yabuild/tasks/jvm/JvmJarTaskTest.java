package com.github.kostyasha.yabuild.tasks.jvm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kostyasha.yabuild.api.TaskState;
import com.github.kostyasha.yabuild.commands.CLI;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectStreamClass;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

class JvmJarTaskTest {
    @Test
    void rebuildsJarWhenInputsOrOutputChange(
            @TestResources(subdir = "projects/jvm_jar")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException, ClassNotFoundException {
        var script = project.resolve("yabuild_module.kts");
        Files.writeString(script, Files.readString(script).replace("source = \"code/Hello.java\"",
                """
                source = "code"
                depends("dependencies")
                moduleJars = listOf("dependencies")
                """));
        var dependency = project.resolve("dependency-one.jar");
        writeDependency(dependency, "original");
        writeDependency(project.resolve("dependency-two.jar"), "unchanged");

        var jar = project.resolve(".yabuild/library/library.jar");
        assertThat(buildLibrary(project)).isEqualTo("SUCCESS");
        try (var input = new ObjectInputStream(Files.newInputStream(jar.resolveSibling(".state.bin"))) {
            @Override
            protected Class<?> resolveClass(ObjectStreamClass descriptor) throws IOException, ClassNotFoundException {
                if (descriptor.getName().contains("JvmJarTask$")) throw new ClassNotFoundException(descriptor.getName());
                return super.resolveClass(descriptor);
            }
        }) {
            assertThat(input.readObject()).isInstanceOf(TaskState.class);
        }
        var savedTime = Files.getLastModifiedTime(jar);
        assertThat(buildLibrary(project)).isEqualTo("UPTODATE");
        assertThat(Files.getLastModifiedTime(jar)).isEqualTo(savedTime);

        var source = project.resolve("code/Hello.java");
        Files.setLastModifiedTime(source, FileTime.from(Instant.now().minusSeconds(120)));
        assertThat(buildLibrary(project)).isEqualTo("UPTODATE");
        Files.writeString(source, "public class Hello { public static final int VERSION = 42; }");
        assertThat(buildLibrary(project)).isEqualTo("SUCCESS");

        Files.delete(project.resolve("code/First.java"));
        var resource = project.resolve("assets/extra.txt");
        Files.writeString(resource, "new resource");
        assertThat(buildLibrary(project)).isEqualTo("SUCCESS");
        try (var archive = new JarFile(jar.toFile())) {
            assertThat(archive.getJarEntry("First.class")).isNull();
            assertThat(archive.getJarEntry("extra.txt")).isNotNull();
        }
        Files.delete(resource);
        assertThat(buildLibrary(project)).isEqualTo("SUCCESS");
        assertThat(Files.readString(project.resolve("jar-events.jsonl")))
                .contains("removed 'assets/extra.txt'")
                .doesNotContain("removed 'resources[");
        try (var archive = new JarFile(jar.toFile())) {
            assertThat(archive.getJarEntry("extra.txt")).isNull();
        }

        writeDependency(dependency, "changed");
        assertThat(buildLibrary(project)).isEqualTo("SUCCESS");
        assertThat(buildLibrary(project)).isEqualTo("UPTODATE");
        Files.delete(jar);
        assertThat(buildLibrary(project)).isEqualTo("SUCCESS");
        assertThat(jar).exists();
        Files.writeString(jar, "corrupt archive");
        assertThat(buildLibrary(project)).isEqualTo("SUCCESS");
        assertThat(buildLibrary(project)).isEqualTo("UPTODATE");
    }

    private static String buildLibrary(Path project) throws IOException {
        var events = project.resolve("jar-events.jsonl");
        assertThat(CLI.getCommandLine().execute("build", "--explain", "-p", project.toString(),
                "--events-file", events.toString(), "//:library")).isZero();
        var mapper = new ObjectMapper();
        for (String line : Files.readAllLines(events)) {
            var event = mapper.readTree(line);
            if (event.path("type").asText().equals("finished") && event.path("task").asText().equals("//:library")) {
                return event.path("result").asText();
            }
        }
        throw new AssertionError("Missing completion event for //:library");
    }

    private static void writeDependency(Path path, String content) throws IOException {
        try (var archive = new JarOutputStream(Files.newOutputStream(path))) {
            archive.putNextEntry(new JarEntry("value.txt"));
            archive.write(content.getBytes(StandardCharsets.UTF_8));
            archive.closeEntry();
        }
    }

    @Test
    void buildsAndMergesJarsUsingModuleConfiguration(
            @TestResources(subdir = "projects/jvm_jar")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        try (var external = new JarOutputStream(Files.newOutputStream(project.resolve("external.jar")))) {
            external.putNextEntry(new JarEntry("META-INF/services/example.Service"));
            external.write("example.First\nexample.Second\n".getBytes(StandardCharsets.UTF_8));
            external.closeEntry();
        }
        for (String dependency : List.of("dependency-one", "dependency-two")) {
            try (var archive = new JarOutputStream(Files.newOutputStream(project.resolve(dependency + ".jar")))) {
                archive.putNextEntry(new JarEntry(dependency + ".txt"));
                archive.closeEntry();
            }
        }

        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:bundle")).isZero();

        try (var jar = new JarFile(project.resolve(".yabuild/bundle/application.jar").toFile())) {
            assertThat(jar.getJarEntry("First.class")).isNotNull();
            assertThat(jar.getJarEntry("Second.class")).isNotNull();
            assertThat(jar.getJarEntry("dependency-one.txt")).isNotNull();
            assertThat(jar.getJarEntry("dependency-two.txt")).isNotNull();
            var manifest = jar.getManifest().getMainAttributes();
            assertThat(manifest.getValue("Main-Class")).isEqualTo("Hello");
            assertThat(manifest.getValue("Implementation-Title")).isEqualTo("Test application");
            try (var services = jar.getInputStream(jar.getJarEntry("META-INF/services/example.Service"))) {
                assertThat(new String(services.readAllBytes(), StandardCharsets.UTF_8))
                        .isEqualTo("example.First\nexample.Second\n");
            }
            try (var clazz = new DataInputStream(jar.getInputStream(jar.getJarEntry("Hello.class")))) {
                clazz.readInt();
                clazz.readUnsignedShort();
                assertThat(clazz.readUnsignedShort()).isEqualTo(55);
            }
        }
    }
}
