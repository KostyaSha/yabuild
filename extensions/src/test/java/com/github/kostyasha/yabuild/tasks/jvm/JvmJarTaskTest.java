package com.github.kostyasha.yabuild.tasks.jvm;

import com.github.kostyasha.yabuild.commands.CLI;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

class JvmJarTaskTest {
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
