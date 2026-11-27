package com.github.kostyasha.yabuild;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

import javax.tools.ToolProvider;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

class KotlinScriptCacheTest {
    private static final String MODE = "yabuild.test.kotlin.script.mode";

    @Test
    @ResourceLock(Resources.SYSTEM_PROPERTIES)
    void reusesBytecodeAndInvalidatesItOnScriptAndClasspathChanges(
            @TestResources(subdir = "projects/kotlin_script_cache")
            @TempDir(factory = TempDirResourcesFactory.class) Path root) throws Exception {
        var dependency = root.resolve("dependency.jar");
        var cache = root.resolve(".yabuild/kotlin-scripts");
        writeDependency(root, dependency, "first");
        assertTasks(root, dependency, "quiet", "first");
        var original = jars(cache);
        assertThat(original).hasSize(2);
        var fixedTime = FileTime.fromMillis(1_700_000_000_000L);
        for (Path jar : original) Files.setLastModifiedTime(jar, fixedTime);

        assertTasks(root, dependency, "verbose", "first");
        assertThat(jars(cache)).containsExactlyElementsOf(original);
        for (Path jar : original) assertThat(Files.getLastModifiedTime(jar)).isEqualTo(fixedTime);

        for (Path jar : original) Files.writeString(jar, "truncated");
        assertTasks(root, dependency, "quiet", "first");
        for (Path jar : original) {
            try (var recovered = new JarFile(jar.toFile())) {
                assertThat(recovered.size()).isPositive();
            }
        }

        writeDependency(root, dependency, "second");
        assertTasks(root, dependency, "quiet", "second");
        assertThat(jars(cache)).hasSize(4);

        Files.writeString(root.resolve("yabuild_module.kts"),
                "\ntasks { register(\"edited\", EmptyTask::class) }\n", StandardOpenOption.APPEND);
        assertTasks(root, dependency, "quiet", "second", "edited");
        assertThat(jars(cache)).hasSize(5);
    }

    private static List<Path> jars(Path cache) throws Exception {
        try (var files = Files.list(cache)) {
            return files.filter(file -> file.getFileName().toString().endsWith(".jar")).sorted().toList();
        }
    }

    private static void assertTasks(Path root, Path dependency, String mode, String namedTask, String... extra)
            throws Exception {
        var thread = Thread.currentThread();
        var previousLoader = thread.getContextClassLoader();
        var previousMode = System.getProperty(MODE);
        try (var loader = new URLClassLoader(new URL[]{dependency.toUri().toURL()}, previousLoader)) {
            thread.setContextClassLoader(loader);
            System.setProperty(MODE, mode);
            try (var project = new Project(root.toFile())) {
                project.loadProject();
                assertThat(project.isDebug()).isEqualTo(mode.equals("verbose"));
                var tasks = project.getModuleRegistry().getOrCreateModule("//").getTasksPlugin().getTaskInstances();
                assertThat(tasks).hasSize(2 + extra.length).containsKeys(mode, namedTask);
                assertThat(tasks.get(namedTask).getDeclaration().getLine()).isEqualTo(5);
                for (String task : extra) assertThat(tasks).containsKey(task);
            }
        } finally {
            thread.setContextClassLoader(previousLoader);
            if (previousMode == null) System.clearProperty(MODE);
            else System.setProperty(MODE, previousMode);
        }
    }

    private static void writeDependency(Path root, Path dependency, String taskName) throws Exception {
        var source = root.resolve("ScriptClasspath.java");
        var classes = Files.createTempDirectory(root, "dependency-classes");
        Files.writeString(source, """
                package fixture;
                public class ScriptClasspath {
                    public static final String TASK_NAME = "%s";
                }
                """.formatted(taskName));
        assertThat(ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", classes.toString(),
                source.toString())).isZero();
        try (var jar = new JarOutputStream(Files.newOutputStream(dependency))) {
            jar.putNextEntry(new JarEntry("fixture/ScriptClasspath.class"));
            Files.copy(classes.resolve("fixture/ScriptClasspath.class"), jar);
            jar.closeEntry();
        }
    }
}
