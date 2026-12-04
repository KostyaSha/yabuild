package com.github.kostyasha.yabuild.tasks.jvm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kostyasha.yabuild.commands.CLI;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class JUnitTaskTest {
    @Test
    void preparesAnExternalJUnitRunWithoutExecutingTestsOrReplacingSavedState(
            @TestResources(subdir = "projects/junit") @TempDir(factory = TempDirResourcesFactory.class)
            Path project) throws IOException {
        writeClasspath(project);
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:test")).isZero();
        var state = project.resolve(".yabuild/test/.state.bin");
        var savedState = Files.readAllBytes(state);
        var source = project.resolve("src/test/java/ExampleTest.java");
        Files.writeString(source, """
                import org.junit.jupiter.api.Test;
                class ExampleTest {
                    @Test void failsIfRun() { throw new AssertionError("Compilation only"); }
                }
                """);
        var output = project.resolve("ide-run");

        assertThat(CLI.getCommandLine().execute("prepare-test", "-p", project.toString(),
                "--source", source.toString(), "--output-dir", output.toString())).isZero();
        assertThat(output.resolve("classes/ExampleTest.class")).isRegularFile();
        var classpath = new ObjectMapper().readTree(output.resolve("classpath.json").toFile());
        assertThat(classpath.get(0).asText()).isEqualTo(output.resolve("classes").toString());
        assertThat(classpath.toString()).contains("src/test/resources", "junit-jupiter-engine");
        var packageOutput = project.resolve("ide-package-run");
        assertThat(CLI.getCommandLine().execute("prepare-test", "-p", project.toString(),
                "--module-dir", project.toString(), "--output-dir", packageOutput.toString())).isZero();
        assertThat(packageOutput.resolve("classes/ExampleTest.class")).isRegularFile();
        assertThat(Files.readString(packageOutput.resolve("classpath.json"))).contains("junit-jupiter-engine");
        var moduleClasspaths = project.resolve("module-classpaths.json");
        assertThat(CLI.getCommandLine().execute("test-classpaths", "-p", project.toString(),
                "--output-file", moduleClasspaths.toString())).isZero();
        var libraries = new ObjectMapper().readTree(moduleClasspaths.toFile()).get("//");
        assertThat(libraries.toString()).contains("junit-jupiter-engine");
        for (var library : libraries) {
            assertThat(Path.of(library.asText())).isNotEqualTo(project.resolve("src/test/resources"));
        }
        assertThat(Files.readAllBytes(state)).containsExactly(savedState);
    }

    @Test
    void rerunsWhenAJarFromModuleJarsChanges(@TestResources(subdir = "projects/junit")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        writeClasspath(project);
        var script = project.resolve("yabuild_module.kts");
        Files.writeString(script, """
                import com.github.kostyasha.yabuild.api.AbstractTask
                import com.github.kostyasha.yabuild.api.Output
                import com.github.kostyasha.yabuild.api.io.Product
                import com.github.kostyasha.yabuild.dsl.Task
                import com.github.kostyasha.yabuild.tasks.jvm.junit

                @Task(version = 1)
                class LibraryJar : AbstractTask() {
                    @Output lateinit var jar: Product
                    override fun doBuild() {
                        jar = Product.newProduct(getModule().file("module-dependency.jar")).fingerprint()
                    }
                }

                tasks {
                    register("library", LibraryJar::class)
                    junit("test") {
                        depends("library")
                        moduleJars = listOf("library")
                        classpathFile = "test.classpath"
                        javaOptions = listOf("-proc:none")
                    }
                }
                """);
        var dependency = project.resolve("module-dependency.jar");
        var events = project.resolve("module-jar-events.jsonl");
        writeFixtureJar(dependency, 1);

        assertThat(testBuild(project, events)).contains("\"task\":\"//:test\",\"result\":\"SUCCESS\"", "\"type\":\"test\"");
        assertThat(testBuild(project, events)).contains("\"task\":\"//:test\",\"result\":\"UPTODATE\"")
                .doesNotContain("\"type\":\"test\"");
        writeFixtureJar(dependency, 2);
        assertThat(testBuild(project, events)).contains("\"task\":\"//:test\",\"result\":\"SUCCESS\"",
                "\"type\":\"test\"", "contents changed for 'classpath[", "module-dependency.jar");
    }

    @Test
    void rerunsTheFullSuiteWhenTestInputsChange(@TestResources(subdir = "projects/junit")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        writeClasspath(project);
        var jar = project.resolve("fixture.jar");
        var classpath = project.resolve("test.classpath");
        Files.writeString(classpath, Files.readString(classpath) + File.pathSeparator + jar);
        writeFixtureJar(jar, 1);
        var source = project.resolve("src/test/java/ExampleTest.java");
        Files.writeString(source, """
                import org.junit.jupiter.api.Test;
                class ExampleTest {
                    @Test void first() {}
                    @Test void second() {}
                }
                """);
        var resources = project.resolve("src/test/resources/junit-task-fixture.txt");
        var events = project.resolve("incremental-tests.jsonl");

        assertThat(testBuild(project, events)).contains("\"result\":\"SUCCESS\"", "first()", "second()");
        assertThat(testBuild(project, events)).contains("\"result\":\"UPTODATE\"").doesNotContain("\"type\":\"test\"");

        Files.writeString(resources, "changed resource");
        assertThat(testBuild(project, events)).contains("\"result\":\"SUCCESS\"", "first()", "second()");
        Files.writeString(source, Files.readString(source).replace("first()", "renamed()"));
        assertThat(testBuild(project, events)).contains("\"result\":\"SUCCESS\"", "renamed()", "second()");
        writeFixtureJar(jar, 2);
        assertThat(testBuild(project, events)).contains("\"result\":\"SUCCESS\"", "renamed()", "second()");
        assertThat(testBuild(project, events)).contains("\"result\":\"UPTODATE\"").doesNotContain("\"type\":\"test\"");

        String selection = "[engine:junit-jupiter]/[class:ExampleTest]/[method:renamed()]";
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "--events-file", events.toString(),
                "--test-id", selection, "--always-run", "//:test", "//:test")).isZero();
        assertThat(Files.readString(events)).contains("\"result\":\"SUCCESS\"", "renamed()").doesNotContain("second()");
        assertThat(testBuild(project, events)).contains("\"result\":\"SUCCESS\"", "renamed()", "second()");
    }

    private static String testBuild(Path project, Path events) throws IOException {
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "--events-file", events.toString(),
                "//:test")).isZero();
        return Files.readString(events);
    }

    private static void writeFixtureJar(Path jar, int value) throws IOException {
        try (var archive = new JarOutputStream(Files.newOutputStream(jar))) {
            var entry = new JarEntry("fixture.txt");
            entry.setTime(0);
            archive.putNextEntry(entry);
            archive.write(value);
            archive.closeEntry();
        }
    }

    @Test
    void runsTestsWithResourcesAndFailsWhenNoTestsRemain(@TestResources(subdir = "projects/junit")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        writeClasspath(project);
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:test")).isZero();

        Files.writeString(project.resolve("src/test/java/ExampleTest.java"), "class Replacement {}");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(), "//:test")).isNotZero();
    }

    @Test
    void reportsEachTestsOutputAndOutcome(@TestResources(subdir = "projects/junit")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        writeClasspath(project);
        Files.writeString(project.resolve("src/test/java/ExampleTest.java"), """
                import org.junit.jupiter.api.Disabled;
                import org.junit.jupiter.api.Test;

                class ExampleTest {
                    @Test void passes() throws InterruptedException {
                        System.out.println("вывод [one]|");
                        var child = new Thread(() -> System.out.println("child output"));
                        child.start();
                        child.join();
                    }
                    @Test void fails() {
                        System.err.print("only in fails");
                        throw new AssertionError("test failure");
                    }
                    @Test @Disabled("skipped on purpose") void skipped() {}
                }
                """);
        var events = project.resolve("events.jsonl");
        var log = project.resolve("build.log");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(),
                "--events-file", events.toString(), "--log-file", log.toString(), "//:test")).isNotZero();
        var mapper = new ObjectMapper();
        Map<String, JsonNode> records = new HashMap<>();
        var taskLog = new StringBuilder();
        for (String line : Files.readAllLines(events)) {
            var record = mapper.readTree(line);
            if (record.path("type").asText().equals("message") && record.path("task").asText().equals("//:test")) {
                taskLog.append(record.path("text").asText()).append('\n');
            }
            if (!record.path("type").asText().equals("test")) continue;
            assertThat(record.path("task").asText()).isEqualTo("//:test");
            records.put(record.path("kind").asText() + ":" + record.path("name").asText(), record);
        }
        var output = records.get("OUTPUT:passes()");
        assertThat(output.path("text").asText()).contains("вывод [one]|", "child output");
        assertThat(output.path("stderr").asBoolean()).isFalse();
        var failedOutput = records.get("OUTPUT:fails()");
        var failure = records.get("FAILED:fails()");
        assertThat(failedOutput.path("stderr").asBoolean()).isTrue();
        assertThat(failedOutput.path("text").asText()).isEqualTo("only in fails");
        assertThat(failedOutput.path("id").asText()).isEqualTo(failure.path("id").asText())
                .isNotEqualTo(output.path("id").asText());
        assertThat(failure.path("details").asText()).contains("AssertionError: test failure", "ExampleTest.fails");
        assertThat(records.get("SKIPPED:skipped()").path("text").asText()).isEqualTo("skipped on purpose");
        assertThat(records.get("FINISHED:passes()").path("durationMillis").isNumber()).isTrue();
        assertThat(records).containsKeys("RUN_STARTED:", "RUN_FINISHED:");
        assertThat(taskLog.toString()).contains("1 tests failed", "1 tests successful")
                .doesNotContain("only in fails", "вывод [one]|", "child output");
        assertThat(Files.readString(log)).containsOnlyOnce("only in fails").containsOnlyOnce("вывод [one]|")
                .containsOnlyOnce("child output");
    }

    @Test
    void keepsLongOutputWithItsTestAndRoutesLateChildOutputToTheTask(@TestResources(subdir = "projects/junit")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        writeClasspath(project);
        Files.writeString(project.resolve("src/test/java/ExampleTest.java"), """
                import java.util.concurrent.CountDownLatch;
                import org.junit.jupiter.api.*;

                @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
                class ExampleTest {
                    static final CountDownLatch secondStarted = new CountDownLatch(1);
                    static Thread child;

                    @Test @Order(1) void first() {
                        System.out.print("x".repeat(8191) + "😀" + "y".repeat(9000));
                        child = new Thread(() -> {
                            try {
                                secondStarted.await();
                                System.err.println("late child output");
                            } catch (InterruptedException ex) {
                                Thread.currentThread().interrupt();
                            }
                        });
                        child.setDaemon(true);
                        child.start();
                    }

                    @Test @Order(2) void second() throws InterruptedException {
                        secondStarted.countDown();
                        child.join();
                        System.err.println("second test output");
                    }
                }
                """);
        var events = project.resolve("tests.jsonl");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(),
                "--events-file", events.toString(), "//:test")).isZero();
        var mapper = new ObjectMapper();
        var first = new StringBuilder();
        var second = new StringBuilder();
        var messages = new StringBuilder();
        for (String line : Files.readAllLines(events)) {
            var record = mapper.readTree(line);
            var text = record.path("text").asText();
            if (record.path("type").asText().equals("message")) {
                messages.append(text).append('\n');
            } else if (record.path("kind").asText().equals("OUTPUT")) {
                if (record.path("name").asText().equals("first()")) first.append(text);
                if (record.path("name").asText().equals("second()")) second.append(text);
            }
        }
        assertThat(first.toString()).isEqualTo("x".repeat(8191) + "😀" + "y".repeat(9000));
        assertThat(second.toString()).isEqualTo("second test output\n");
        assertThat(messages.toString()).containsOnlyOnce("late child output").doesNotContain("second test output");
    }

    @Test
    void runsJupiterTestsInParallel(@TestResources(subdir = "projects/junit")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        writeClasspath(project);
        var config = project.resolve("yabuild_module.kts");
        Files.writeString(config, Files.readString(config).replace("junit(\"test\") {",
                "junit(\"test\") {\n        parallelism = \"2\""));
        Files.writeString(project.resolve("src/test/java/ExampleTest.java"), """
                import java.util.concurrent.CountDownLatch;
                import java.util.concurrent.TimeUnit;
                import org.junit.jupiter.api.Test;
                import static org.junit.jupiter.api.Assertions.assertTrue;

                class ExampleTest {
                    static final CountDownLatch bothTestsStarted = new CountDownLatch(2);
                    @Test void first() throws InterruptedException { awaitOtherTest(); }
                    @Test void second() throws InterruptedException { awaitOtherTest(); }
                    void awaitOtherTest() throws InterruptedException {
                        bothTestsStarted.countDown();
                        assertTrue(bothTestsStarted.await(10, TimeUnit.SECONDS));
                    }
                }
                """);
        var log = project.resolve("build.log");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(),
                "--log-file", log.toString(), "//:test")).isZero();
        assertThat(Files.readString(log)).contains("2 tests successful");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void runsClassesInConcurrentForks(boolean reuseForks, @TestResources(subdir = "projects/junit")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        writeClasspath(project);
        var config = project.resolve("yabuild_module.kts");
        Files.writeString(config, Files.readString(config).replace("junit(\"test\") {",
                "junit(\"test\") {\n        forks = \"2\"\n        reuseForks = " + reuseForks));
        Files.writeString(project.resolve("src/test/java/ExampleTest.java"), """
                import java.nio.file.Files;
                import java.nio.file.Path;
                import org.junit.jupiter.api.Nested;
                import org.junit.jupiter.api.Test;
                import static org.junit.jupiter.api.Assertions.assertFalse;
                import static org.junit.jupiter.api.Assertions.assertTrue;

                class ExampleTest {
                    @Test void first() throws Exception { ForkFixture.meet("first", "second"); }
                    @Nested class NestedTests {
                        @Test void nested() throws Exception { ForkFixture.record("nested"); }
                    }
                }
                class SecondTest {
                    @Test void second() throws Exception { ForkFixture.meet("second", "first"); }
                }
                class ThirdTest {
                    @Test void third() throws Exception {
                        ForkFixture.record("third");
                        assertFalse(Files.exists(Path.of("third-fails")));
                    }
                }
                class ForkFixture {
                    static void record(String name) throws Exception {
                        Files.writeString(Path.of(name + ".pid"), Long.toString(ProcessHandle.current().pid()));
                    }
                    static void meet(String name, String peer) throws Exception {
                        record(name);
                        var other = Path.of(peer + ".pid");
                        for (int i = 0; i < 200 && !Files.exists(other); i++) Thread.sleep(50);
                        assertTrue(Files.exists(other), "Expected concurrent test class " + peer);
                    }
                }
                """);

        var events = project.resolve("forks.jsonl");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(),
                "--events-file", events.toString(), "//:test")).isZero();
        var pids = new HashSet<String>();
        for (var name : List.of("first", "second", "third")) {
            pids.add(Files.readString(project.resolve(name + ".pid")));
        }
        assertThat(pids).hasSize(reuseForks ? 2 : 3);
        assertThat(Files.readString(project.resolve("nested.pid"))).isEqualTo(Files.readString(project.resolve("first.pid")));

        var mapper = new ObjectMapper();
        var ids = new HashSet<String>();
        var summary = false;
        for (var line : Files.readAllLines(events)) {
            var record = mapper.readTree(line);
            if (record.path("kind").asText().equals("STARTED")) {
                assertThat(record.path("id").asText()).startsWith("fork-");
                assertThat(ids.add(record.path("id").asText())).isTrue();
            }
            summary |= record.path("text").asText().equals("JUnit totals: 4 found, 4 passed, 0 failed, 0 skipped, 0 aborted");
        }
        assertThat(summary).isTrue();

        Files.createFile(project.resolve("third-fails"));
        var log = project.resolve("failure.log");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(),
                "--always-run", "//:test", "--log-file", log.toString(), "//:test")).isNotZero();
        assertThat(Files.readString(log)).contains("JUnit totals: 4 found, 3 passed, 1 failed");
    }

    @Test
    void rerunsOnlyTheSelectedInvocationFromAForkedBuild(@TestResources(subdir = "projects/junit")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws IOException {
        writeClasspath(project);
        var config = project.resolve("yabuild_module.kts");
        Files.writeString(config, Files.readString(config).replace("junit(\"test\") {",
                "junit(\"test\") {\n        forks = \"2\"\n        reuseForks = false"));
        Files.writeString(project.resolve("src/test/java/ExampleTest.java"), """
                import java.nio.file.Files;
                import java.nio.file.Path;
                import org.junit.jupiter.api.*;
                import org.junit.jupiter.params.ParameterizedTest;
                import org.junit.jupiter.params.provider.ValueSource;
                import java.util.List;

                class ExampleTest {
                    @ParameterizedTest(name = "same name")
                    @ValueSource(ints = {1, 2})
                    void invocation(int number) throws Exception {
                        Files.createFile(Path.of("invocation-" + number));
                        System.out.println("invocation log " + number);
                    }

                    @TestFactory
                    List<DynamicTest> dynamic() {
                        return List.of(DynamicTest.dynamicTest("same dynamic name", () -> Files.createFile(Path.of("dynamic-1"))),
                                       DynamicTest.dynamicTest("same dynamic name", () -> Files.createFile(Path.of("dynamic-2"))));
                    }
                }
                """);
        var events = project.resolve("tests.jsonl");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(),
                "--events-file", events.toString(), "//:test")).isZero();
        var mapper = new ObjectMapper();
        var selectors = new HashMap<String, String>();
        for (var line : Files.readAllLines(events)) {
            var record = mapper.readTree(line);
            if (!record.has("selector")) continue;
            assertThat(record.path("id").asText()).startsWith("fork-");
            var selector = record.path("selector").asText();
            assertThat(selector).startsWith("[engine:");
            selectors.put(record.path("name").asText() + ":" + selector.substring(selector.lastIndexOf('#')), selector);
        }
        for (var kind : List.of("invocation", "dynamic")) {
            var first = project.resolve(kind + "-1");
            var second = project.resolve(kind + "-2");
            Files.delete(first);
            Files.delete(second);
            var selector = selectors.get((kind.equals("dynamic") ? "same dynamic name" : "same name") + ":#2]");
            assertThat(selector).isNotNull();
            assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(),
                    "--events-file", events.toString(), "--test-id", selector, "//:test")).isZero();
            assertThat(first).doesNotExist();
            assertThat(second).exists();
            assertThat(Files.readAllLines(events).stream().filter(line -> line.contains("\"selector\":")).count())
                    .isEqualTo(1);
        }
        var missing = selectors.get("same name:#2]").replace("#2]", "#3]");
        assertThat(CLI.getCommandLine().execute("build", "-p", project.toString(),
                "--events-file", events.toString(), "--test-id", missing, "//:test")).isNotZero();
        assertThat(Files.readString(events)).contains("No test found with ID").doesNotContain("\"selector\":");
    }

    private static void writeClasspath(Path project) throws IOException {
        String classpath = System.getProperty("java.class.path");
        Files.writeString(project.resolve("test.classpath"), Arrays.stream(classpath.split(Pattern.quote(File.pathSeparator)))
                .filter(entry -> !entry.isEmpty()).map(entry -> Path.of(entry).toAbsolutePath().toString())
                .collect(Collectors.joining(File.pathSeparator)));
    }
}
