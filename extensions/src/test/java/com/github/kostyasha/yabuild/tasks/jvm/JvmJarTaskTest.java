package com.github.kostyasha.yabuild.tasks.jvm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kostyasha.yabuild.api.TaskState;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.commands.CLI;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.DataInputStream;
import java.io.File;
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
    void preservesJarClasspathAndReusesProductsAfterMovingTheProject(@TempDir Path workspace) throws Exception {
        var project = Files.createDirectory(workspace.resolve("before"));
        Files.writeString(project.resolve("Main.java"), "class Main {}");
        var manifest = Files.createDirectories(project.resolve("resources/META-INF")).resolve("MANIFEST.MF");
        Files.writeString(manifest, "Manifest-Version: 1.0\nClass-Path: libraries/base.jar\nImplementation-Title: Example\n\n");
        Files.writeString(project.resolve("yabuild_module.kts"), """
                import com.github.kostyasha.yabuild.tasks.jvm.jvmJar
                tasks {
                    jvmJar("library") {
                        source = "Main.java"
                        resources = listOf("resources")
                        jarName = "library.jar"
                        manifestClasspath = listOf("libraries/base.jar", "libraries/with space.jar")
                    }
                }
                """);
        assertThat(buildLibrary(project)).isEqualTo("SUCCESS");
        var moved = Files.move(project, workspace.resolve("after"));
        assertThat(buildLibrary(moved)).isEqualTo("UPTODATE");
        var jarPath = moved.resolve(".yabuild/library/library.jar");
        try (var jar = new JarFile(jarPath.toFile())) {
            var attributes = jar.getManifest().getMainAttributes();
            assertThat(attributes.getValue("Class-Path")).isEqualTo("libraries/base.jar libraries/with%20space.jar");
            assertThat(attributes.getValue("Implementation-Title")).isEqualTo("Example");
        }
        var snapshot = moved.resolve("state.json");
        assertThat(CLI.getCommandLine().execute("task-state", "-p", moved.toString(),
                "--output-file", snapshot.toString(), "//:library")).isZero();
        var output = new ObjectMapper().readTree(snapshot.toFile()).get("output");
        assertThat(output.get("source").asText()).isEqualTo(jarPath.toString());
    }

    @Test
    void exportsMainLibrariesAndPreparesTheApplicationRuntime(@TempDir Path project) throws IOException {
        Files.writeString(project.resolve("yabuild_module.kts"), """
                import com.github.kostyasha.yabuild.tasks.jvm.jvmJar
                tasks {
                    jvmJar("leaf") { source = "Leaf.java"; jarName = "leaf.jar" }
                    jvmJar("middle") {
                        source = "Middle.java"
                        jarName = "middle.jar"
                        moduleJars = listOf("leaf")
                        depends(moduleJars)
                    }
                    jvmJar("app") {
                        source = "Main.java"
                        jarName = "app.jar"
                        moduleJars = listOf("middle")
                        depends(moduleJars)
                    }
                }
                """);
        Files.writeString(project.resolve("Leaf.java"), "class Leaf {}");
        Files.writeString(project.resolve("Middle.java"), "class Middle { Leaf leaf = new Leaf(); }");
        var source = Files.writeString(project.resolve("Main.java"),
                "class Main { public static void main(String[] args) { new Middle(); } }");
        var model = project.resolve("module-classpaths.json");
        var appJar = project.resolve(".yabuild/app/app.jar");
        var middleJar = project.resolve(".yabuild/middle/middle.jar");
        var leafJar = project.resolve(".yabuild/leaf/leaf.jar");
        assertThat(CLI.getCommandLine().execute("jvm-classpaths", "-p", project.toString(),
                "--output-file", model.toString())).isZero();
        var classpaths = new ObjectMapper().readTree(model.toFile());
        assertThat(classpaths.get("main").get("//")).extracting(entry -> Path.of(entry.asText()))
                .containsExactlyInAnyOrder(leafJar, middleJar);
        assertThat(classpaths.get("test").isEmpty()).isTrue();
        assertThat(appJar).doesNotExist();

        var output = project.resolve("ide-run");
        assertThat(CLI.getCommandLine().execute("prepare-application", "-p", project.toString(),
                "--source", source.toString(), "--output-dir", output.toString())).isZero();
        assertThat(appJar).isRegularFile();
        var runtime = new ObjectMapper().readTree(output.resolve("classpath.json").toFile());
        assertThat(runtime).extracting(entry -> Path.of(entry.asText())).containsExactly(appJar, middleJar, leafJar);
    }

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
        return buildJar(project, "//:library");
    }

    private static String buildJar(Path project, String task) throws IOException {
        var events = project.resolve("jar-events.jsonl");
        assertThat(CLI.getCommandLine().execute("build", "--explain", "-p", project.toString(),
                "--events-file", events.toString(), task)).isZero();
        var mapper = new ObjectMapper();
        for (String line : Files.readAllLines(events)) {
            var event = mapper.readTree(line);
            if (event.path("type").asText().equals("finished") && event.path("task").asText().equals(task)) {
                return event.path("result").asText();
            }
        }
        throw new AssertionError("Missing completion event for " + task);
    }

    private static void writeDependency(Path path, String content) throws IOException {
        writeArchive(path, "value.txt", content);
    }

    private static void writeArchive(Path path, String entry, String content) throws IOException {
        try (var archive = new JarOutputStream(Files.newOutputStream(path))) {
            archive.putNextEntry(new JarEntry(entry));
            archive.write(content.getBytes(StandardCharsets.UTF_8));
            archive.closeEntry();
        }
    }

    @Test
    void rebuildsFatJarWhenResolvedArchivesChange(
            @TestResources(subdir = "projects/jvm_jar")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        var script = project.resolve("yabuild_module.kts");
        Files.writeString(script, Files.readString(script).replace("archives = listOf(\"external.jar\")",
                "archives = listOf(\"external.jar\")\n        classpathFile = \"bundle.classpath\""));
        var moduleJar = project.resolve("dependency-one.jar");
        var otherModuleJar = project.resolve("dependency-two.jar");
        var external = project.resolve("external.jar");
        var first = project.resolve("first.jar");
        var second = project.resolve("second.jar");
        var classpath = project.resolve("bundle.classpath");
        writeDependency(moduleJar, "original");
        writeDependency(otherModuleJar, "shadowed");
        writeArchive(external, "external.txt", "original");
        writeArchive(first, "classpath.txt", "first");
        writeArchive(second, "classpath.txt", "second");
        Files.writeString(classpath, "first.jar" + File.pathSeparator + "second.jar");

        var jar = project.resolve(".yabuild/bundle/application.jar");
        assertThat(buildJar(project, "//:bundle")).isEqualTo("SUCCESS");
        try (var stream = new ObjectInputStream(Files.newInputStream(jar.resolveSibling(".state.bin")))) {
            var state = (TaskState) stream.readObject();
            var inputs = state.getInput("inputJars");
            assertThat(inputs).isExactlyInstanceOf(ProductsProvider.class);
            var products = ((ProductsProvider) inputs).get();
            assertThat(products)
                    .extracting(Product::getSrcFile)
                    .containsSubsequence(moduleJar.toFile(), otherModuleJar.toFile(), external.toFile(), first.toFile(), second.toFile());
            assertThat(products).allSatisfy(product -> assertThat(product.getDigest()).hasSize(20));
        }
        assertThat(readEntry(jar, "value.txt")).isEqualTo("original");
        assertThat(readEntry(jar, "classpath.txt")).isEqualTo("first");
        var savedTime = Files.getLastModifiedTime(jar);
        Files.setLastModifiedTime(external, FileTime.from(Instant.now().minusSeconds(120)));
        assertThat(buildJar(project, "//:bundle")).isEqualTo("UPTODATE");
        assertThat(Files.getLastModifiedTime(jar)).isEqualTo(savedTime);

        writeDependency(moduleJar, "updated");
        assertThat(buildJar(project, "//:bundle")).isEqualTo("SUCCESS");
        assertThat(readEntry(jar, "value.txt")).isEqualTo("updated");
        writeArchive(external, "external.txt", "updated");
        assertThat(buildJar(project, "//:bundle")).isEqualTo("SUCCESS");
        assertThat(readEntry(jar, "external.txt")).isEqualTo("updated");
        Files.writeString(classpath, "second.jar" + File.pathSeparator + "first.jar");
        assertThat(buildJar(project, "//:bundle")).isEqualTo("SUCCESS");
        assertThat(readEntry(jar, "classpath.txt")).isEqualTo("second");
        Files.writeString(classpath, "first.jar");
        assertThat(buildJar(project, "//:bundle")).isEqualTo("SUCCESS");
        assertThat(readEntry(jar, "classpath.txt")).isEqualTo("first");
        Files.delete(jar);
        assertThat(buildJar(project, "//:bundle")).isEqualTo("SUCCESS");
        assertThat(buildJar(project, "//:bundle")).isEqualTo("UPTODATE");
    }

    private static String readEntry(Path jar, String entry) throws IOException {
        try (var archive = new JarFile(jar.toFile());
             var input = archive.getInputStream(archive.getJarEntry(entry))) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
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
