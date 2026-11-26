package com.github.kostyasha.yabuild.commands;

import com.github.kostyasha.yabuild.api.TaskState;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.apache.commons.codec.digest.DigestUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.PrintStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

class ImplementationClassesTest {
    @Test
    @ResourceLock(Resources.SYSTEM_OUT)
    void rebuildsOnlyConsumersOfChangedBytecode(@TestResources(subdir = "projects/implementation")
                                               @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        Path jar = project.resolve("helpers.jar");
        compileHelpers(jar, "one");
        assertThat(build(project, jar)).contains("first NEW", "second NEW", "independent NEW");
        assertThat(build(project, jar)).contains("first UP-TO DATE", "second UP-TO DATE", "independent UP-TO DATE");

        compileHelpers(jar, "two");
        String changed = build(project, jar);
        assertThat(changed).contains("first CHANGED", "second CHANGED", "independent UP-TO DATE", "manual UP-TO DATE", "all UP-TO DATE");
        assertThat(changed.lines().map(String::trim)
                .filter(line -> line.endsWith("Implementation class 'library.Shared': checksum changed.")).count()).isEqualTo(2);
        assertThat(Files.readString(project.resolve(".yabuild/first/value"))).isEqualTo("two");
        assertThat(Files.readString(project.resolve(".yabuild/second/value"))).isEqualTo("two");
        assertThat(Files.readString(project.resolve(".yabuild/manual/value"))).isEqualTo("one");
        assertThat(build(project, jar)).contains("first UP-TO DATE", "second UP-TO DATE", "independent UP-TO DATE");

        Path module = project.resolve("yabuild_module.groovy");
        Files.writeString(module, Files.readString(module).replace("Bridge.value()", "Bridge.value() + '!'"));
        assertThat(build(project, jar)).contains("first CHANGED", "second UP-TO DATE", "independent UP-TO DATE",
                "Implementation class 'projects.implementation.LocalHelper': checksum changed.");
        assertThat(Files.readString(project.resolve(".yabuild/first/value"))).isEqualTo("two!");

        Path stateFile = project.resolve(".yabuild/first/.state.bin");
        TaskState legacy = readState(project, "first");
        legacy.setImplementationClasses(null);
        try (var output = new ObjectOutputStream(Files.newOutputStream(stateFile))) {
            output.writeObject(legacy);
        }
        assertThat(build(project, jar)).contains("first CHANGED", "No saved implementation class checksums.",
                "second UP-TO DATE", "independent UP-TO DATE");
        assertThat(build(project, jar)).contains("first UP-TO DATE");
    }

    @Test
    @ResourceLock(Resources.SYSTEM_OUT)
    void switchesBetweenVersionAndClassChecksums(@TestResources(subdir = "projects/implementation")
                                                @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        Path jar = project.resolve("helpers.jar");
        compileHelpers(jar, "one");
        assertThat(build(project, jar)).contains("manual NEW");
        Path module = project.resolve("yabuild_module.groovy");
        String original = Files.readString(module);

        Files.writeString(module, original.replace("version = 7", "version = 8"));
        assertThat(build(project, jar)).contains("manual CHANGED", "Task version changed from 7 to 8.");
        assertThat(build(project, jar)).contains("manual UP-TO DATE");

        Files.writeString(module, original.replace("version = 7", "version = Task.AUTO_VERSION"));
        assertThat(build(project, jar)).contains("manual CHANGED", "Switched to automatic implementation tracking.");
        assertThat(build(project, jar)).contains("manual UP-TO DATE");
        compileHelpers(jar, "two");
        assertThat(build(project, jar)).contains("manual CHANGED");
        assertThat(Files.readString(project.resolve(".yabuild/manual/value"))).isEqualTo("two");

        Files.writeString(module, original);
        assertThat(build(project, jar)).contains("manual CHANGED", "Switched to manual task version 7.");
        assertThat(build(project, jar)).contains("manual UP-TO DATE");
        try (var input = new ObjectInputStream(Files.newInputStream(project.resolve(".yabuild/manual/.state.bin")))) {
            TaskState state = (TaskState) input.readObject();
            assertThat(state.getTaskVersion()).isEqualTo(7);
            assertThat(state.getImplementationClasses()).isNull();
        }
    }

    @Test
    @ResourceLock(Resources.SYSTEM_OUT)
    void selectsChecksumStrategyPerTask(@TestResources(subdir = "projects/implementation")
                                        @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        Path jar = project.resolve("helpers.jar");
        compileHelpers(jar, "one");
        assertThat(build(project, jar)).contains("first NEW", "second NEW");
        Path module = project.resolve("yabuild_module.groovy");
        String original = Files.readString(module);
        Files.writeString(module, original.replace("version = Task.AUTO_VERSION", "strategy = Sha512Classes") + """
                class Sha512Classes extends com.github.kostyasha.yabuild.build.ImplementationClasses {
                    @Override protected String checksum(byte[] bytes) {
                        org.apache.commons.codec.digest.DigestUtils.sha512Hex(bytes)
                    }
                }
                """);
        String builtin = "com.github.kostyasha.yabuild.build.ImplementationClasses";
        String sha512 = "projects.implementation.Sha512Classes";
        assertThat(build(project, jar)).contains("first CHANGED", "second UP-TO DATE", "independent UP-TO DATE",
                "Implementation strategy changed from " + builtin + " to " + sha512 + ".");
        try (var archive = new JarFile(jar.toFile());
             var in = archive.getInputStream(archive.getJarEntry("library/Shared.class"))) {
            byte[] shared = in.readAllBytes();
            assertThat(readState(project, "first").getImplementationClasses()).containsEntry("library.Shared", DigestUtils.sha512Hex(shared));
            assertThat(readState(project, "second").getImplementationClasses()).containsEntry("library.Shared", DigestUtils.sha256Hex(shared));
        }
        assertThat(build(project, jar)).contains("first UP-TO DATE", "second UP-TO DATE");
        compileHelpers(jar, "two");
        String changed = build(project, jar);
        assertThat(changed).contains("first CHANGED", "second CHANGED", "independent UP-TO DATE", "manual UP-TO DATE");
        assertThat(changed.lines().map(String::trim)
                .filter(line -> line.endsWith("Implementation class 'library.Shared': checksum changed.")).count()).isEqualTo(2);

        Files.writeString(module, original);
        assertThat(build(project, jar)).contains("first CHANGED", "second UP-TO DATE",
                "Implementation strategy changed from " + sha512 + " to " + builtin + ".");
        assertThat(build(project, jar)).contains("first UP-TO DATE");
    }

    @Test
    @ResourceLock(Resources.SYSTEM_OUT)
    void acceptsCustomDependencyDiscovery(@TestResources(subdir = "projects/implementation")
                                         @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        Path jar = project.resolve("helpers.jar");
        compileHelpers(jar, "one");
        Path module = project.resolve("yabuild_module.groovy");
        String script = Files.readString(module).replace("version = Task.AUTO_VERSION", "strategy = LibraryVersion") + """
                class LibraryVersion implements com.github.kostyasha.yabuild.api.TaskVersionStrategy {
                    Map<String, String> snapshot(AbstractTask task) {
                        ['helpers.jar': org.apache.commons.codec.digest.DigestUtils.sha256Hex(
                            task.module.project.file('helpers.jar').bytes)]
                    }
                }
                class OtherLibraryVersion extends LibraryVersion {}
                """;
        Files.writeString(module, script);
        assertThat(build(project, jar)).contains("first NEW");
        assertThat(build(project, jar)).contains("first UP-TO DATE");
        compileHelpers(jar, "two");
        assertThat(build(project, jar)).contains("first CHANGED", "Implementation input 'helpers.jar': checksum changed.");
        Files.writeString(module, script.replace("strategy = LibraryVersion", "strategy = OtherLibraryVersion"));
        assertThat(build(project, jar)).contains("first CHANGED", "Implementation strategy changed from " +
                "projects.implementation.LibraryVersion to projects.implementation.OtherLibraryVersion.");
        assertThat(build(project, jar)).contains("first UP-TO DATE");
    }

    private static TaskState readState(Path project, String name) throws Exception {
        try (var input = new ObjectInputStream(Files.newInputStream(project.resolve(".yabuild/" + name + "/.state.bin")))) {
            return (TaskState) input.readObject();
        }
    }

    private static void compileHelpers(Path jar, String value) throws IOException {
        Path dir = Files.createTempDirectory(jar.getParent(), "compile");
        Path shared = Files.writeString(dir.resolve("Shared.java"),
                "package library; public class Shared { public static String value() { return \"" + value + "\"; } }");
        Path bridge = Files.writeString(dir.resolve("Bridge.java"),
                "package library; public class Bridge { public static String value() { return Shared.value(); } }");
        Path unrelated = Files.writeString(dir.resolve("Unrelated.java"),
                "package library; public class Unrelated { public static String value() { return \"constant\"; } }");
        assertThat(ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "--release", "17", "-d", dir.toString(),
                shared.toString(), bridge.toString(), unrelated.toString())).isZero();
        try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
            for (String name : List.of("Shared", "Bridge", "Unrelated")) {
                String path = "library/" + name + ".class";
                out.putNextEntry(new JarEntry(path));
                Files.copy(dir.resolve(path), out);
                out.closeEntry();
            }
        }
    }

    private static String build(Path project, Path jar) throws Exception {
        ClassLoader previous = Thread.currentThread().getContextClassLoader();
        PrintStream console = System.out;
        var bytes = new ByteArrayOutputStream();
        try (var loader = new URLClassLoader(new URL[]{jar.toUri().toURL()}, previous);
             var out = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            Thread.currentThread().setContextClassLoader(loader);
            System.setOut(out);
            assertThat(CLI.getCommandLine().execute("build", "--explain", "-p", project.toString(), "//:all"))
                    .as(bytes.toString(StandardCharsets.UTF_8)).isZero();
        } finally {
            System.setOut(console);
            Thread.currentThread().setContextClassLoader(previous);
        }
        return bytes.toString(StandardCharsets.UTF_8).replaceAll("\\x1B\\[[0-9;]*m", "");
    }
}
