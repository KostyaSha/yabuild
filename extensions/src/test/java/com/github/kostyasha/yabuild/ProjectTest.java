package com.github.kostyasha.yabuild;

import com.github.kostyasha.yabuild.api.io.StringProvider;
import com.github.kostyasha.yabuild.tasks.java.IsolationMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import com.github.kostyasha.yabuild.tasks.maven.MavenRepo;
import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask;
import com.sun.net.httpserver.HttpServer;
import com.github.kostyasha.yabuild.build.BuildPlan;
import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.test.asserts.BuildOrderAssert;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.graph.TasksGraph;
import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static java.util.Arrays.asList;
import static org.assertj.core.api.Assertions.assertThat;

public class ProjectTest {
    static {
        System.setProperty("java.io.tmpdir", "target");
    }

    @TempDir
    Path tempDir;

    @Test
    public void argDep() throws YABuildException, IOException {
        final Project project = new Project(prepareProject("arg_to_desktop"));
        project.loadProject();
        final BuildPlan buildPlan = project.startTask("//:task");

        assertThat(buildPlan.getResult()).isEqualTo(TaskResult.SUCCESS);
        final List<AbstractTask> buildOrder = buildPlan.getBuildOrder();

        assertThat(buildOrder)
                .hasSize(3);
        BuildOrderAssert.assertThat(buildOrder)
                .orderByPaths(asList(
                        "//:out",
                        "//:input-output",
                        "//:task"));
        BuildOrderAssert.assertThat(buildOrder)
                .allResults(TaskResult.SUCCESS);
        final AbstractTask lastTask = buildOrder.get(1);

        final StringProvider output = (StringProvider) lastTask.getOutput();
        assertThat(output.get())
                .isEqualTo("out string");

        BuildPlan repeat = project.startTask("//:task");
        assertThat(repeat.getBuildOrder().get(1).getResult()).isEqualTo(TaskResult.UPTODATE);
        assertThat(repeat.getResult()).isEqualTo(TaskResult.SUCCESS);
    }

    @Test
    public void multi() throws YABuildException, IOException {
        final Project project = new Project(prepareProject("multiproject"));
        project.loadProject();
        final BuildPlan buildPlan = project.startAllTasks();

        assertThat(buildPlan.getResult())
                .isEqualTo(TaskResult.SUCCESS);

        // if we want to dump dependency tree
        final TasksGraph mGraph = project.getMGraph();
//        mGraph.printBuildOrderAll(;

//        final File file = new File("graph.dot");
//        mGraph.exportDotFile(file);
//
//        mGraph.exportImage(new File("image.png"));
//        mGraph.exportGraphML(new File("some.graphml"));
    }

    @Test
    public void startTask() throws YABuildException, IOException {
        final Project project = new Project(prepareProject("multiproject"));
        project.loadProject();
        project.startTask("//module1:myotherTask2");
    }

    @Test
    public void referenceVariable() throws YABuildException, IOException {
        final Project project = new Project(prepareProject("reference_variable"));
        project.loadProject();
        project.setDebug(true);
        final BuildPlan buildPlan = project.startTask("//:input");
        assertThat(buildPlan.getResult())
                .isEqualTo(TaskResult.SUCCESS);
    }


    @Nested
    public class Tasks {
        @Test
        public void all() throws YABuildException, IOException {
            final Project project = new Project(prepareProject("tasks/all"));
            project.loadProject();
            final BuildPlan buildPlan = project.startTask("//:inputProject");

            assertThat(buildPlan.getResult())
                    .isEqualTo(TaskResult.SUCCESS);
        }

        @Test
        public void javac() throws YABuildException, IOException {
            final Project project = new Project(prepareProject("tasks/javac"));
            project.loadProject();
            final BuildPlan buildPlan = project.startTask("//:printJavac");
            final List<AbstractTask> buildOrder = buildPlan.getBuildOrder();
            BuildOrderAssert.assertThat(buildOrder)
                    .allResults(TaskResult.SUCCESS);
        }


        @Test
        public void mavenrepo() throws YABuildException, IOException {
            BuildPlan buildPlan = buildWithLocalRepository("tasks/mavenrepo", "//:maven_repo", "//:maven_repo");
            final List<AbstractTask> buildOrder = buildPlan.getBuildOrder();
            BuildOrderAssert.assertThat(buildOrder)
                    .allResults(TaskResult.SUCCESS);
        }

        @Test
        public void javatask() throws YABuildException, IOException {
            BuildPlan buildPlan = buildWithLocalRepository("tasks/javatask", "//:deps", "//:javatask");
            final List<AbstractTask> buildOrder = buildPlan.getBuildOrder();
            BuildOrderAssert.assertThat(buildOrder)
                    .allResults(TaskResult.SUCCESS);
        }

        @ParameterizedTest
        @EnumSource(IsolationMode.class)
        void javaEntryPointHonorsMode(IsolationMode mode) throws IOException {
            Files.writeString(tempDir.resolve("yabuild_module.groovy"), """
                    import com.github.kostyasha.yabuild.tasks.java.JavaTask
                    import com.github.kostyasha.yabuild.tasks.java.IsolationMode
                    tasks.register("run", JavaTask) {
                        isolation = com.github.kostyasha.yabuild.api.isolation.IsolationMode.CLASSLOADER
                        isolationMode = IsolationMode.%s
                        taskClass = "Entry"
                        sources = productsBuilder().includeDir("src")
                    }
                    """.formatted(mode.name()));
            Path source = Files.createDirectories(tempDir.resolve("src")).resolve("Entry.java");
            Files.writeString(source, """
                    public class Entry implements Runnable {
                        public void run() {
                            if ((ProcessHandle.current().pid() != %dL) != %s)
                                throw new AssertionError("Unexpected process");
                            if (getClass().getClassLoader() != Thread.currentThread().getContextClassLoader())
                                throw new AssertionError("Unexpected context loader");
                        }
                    }
                    """.formatted(ProcessHandle.current().pid(), mode == IsolationMode.ISOLATION_FORK));
            try (var project = new Project(tempDir.toFile())) {
                project.loadProject();
                assertThat(project.startTask("//:run").getResult()).isEqualTo(TaskResult.SUCCESS);
            }
        }

        private BuildPlan buildWithLocalRepository(String fixture, String repositoryTask, String target) throws IOException {
            Project project = new Project(prepareProject(fixture));
            project.loadProject();
            MavenRepoTask download = (MavenRepoTask) project.getModuleRegistry().getTask(repositoryTask);
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            try {
                Path jar = Path.of(FileUtils.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                server.createContext("/commons-io/commons-io/2.18.0/commons-io-2.18.0.jar", exchange -> {
                    try (exchange) {
                        exchange.sendResponseHeaders(200, Files.size(jar));
                        Files.copy(jar, exchange.getResponseBody());
                    }
                });
                server.start();
                download.mavenRepo = new MavenRepo("test", "http://127.0.0.1:" + server.getAddress().getPort());
                download.cacheDirectory = tempDir.resolve("maven-cache").toString();
                return project.startTask(target);
            } catch (java.net.URISyntaxException e) {
                throw new IOException(e);
            } finally {
                server.stop(0);
            }
        }

        @Test
        public void scriptedTask() throws YABuildException, IOException {
            final Project project = new Project(prepareProject("tasks/scripted"));
            project.loadProject();
            project.setDebug(true);
            final BuildPlan buildPlan = project.startTask("//:all");
            final List<AbstractTask> buildOrder = buildPlan.getBuildOrder();
            BuildOrderAssert.assertThat(buildOrder)
                    .allResults(TaskResult.SUCCESS);
        }
    }


    @Test
    public void empty() throws YABuildException, IOException {
        final Project project = new Project(prepareProject("empty"));
        project.loadProject();
        Assertions.assertThrows(IllegalArgumentException.class, () -> {
            project.startTask("//:te");
        });
    }

    @Test
    public void kotlinDsl() throws YABuildException, IOException {
        final Project project = new Project(prepareProject("kotlin_dsl"));
        project.loadProject();
        assertThat(project.isDebug()).isFalse();
        assertThat(project.getModuleRegistry().getTask("//:first").getClass())
                .isSameAs(com.github.kostyasha.yabuild.tasks.EmptyTask.class);
        assertThat(project.getModuleRegistry().getTask("//:second").getClass())
                .isNotSameAs(project.getModuleRegistry().getTaskInstance("//:second").getTaskClass());
        final BuildPlan buildPlan = project.startTask("//:second");

        assertThat(buildPlan.getResult())
                .isEqualTo(TaskResult.SUCCESS);
        BuildOrderAssert.assertThat(buildPlan.getBuildOrder())
                .orderByPaths(asList("//:first", "//:second"))
                .allResults(TaskResult.SUCCESS);
    }

    @Test
    public void dependsModify() throws YABuildException, IOException {
        final Project project = new Project(prepareProject("dependson_modify"));
        project.loadProject();
        final BuildPlan buildPlan = project.startTask("//:task2");

        assertThat(buildPlan.getResult()).isEqualTo(TaskResult.SUCCESS);
        final List<AbstractTask> buildOrder = buildPlan.getBuildOrder();

        assertThat(buildOrder)
                .hasSize(2);
        BuildOrderAssert.assertThat(buildOrder)
                .orderByPaths(asList("//:task1", "//:task2"));
        BuildOrderAssert.assertThat(buildOrder)
                .allResults(TaskResult.SUCCESS);
    }


    @Test
    public void task_depensOn() throws YABuildException, IOException, IOException {
        final Project project = new Project(prepareProject("task_dependson"));
        project.loadProject();
        project.setDebug(true);
        final BuildPlan buildPlan = project.startTask("//:myotherTask2");

        assertThat(buildPlan.getResult())
                .isEqualTo(TaskResult.SUCCESS);
        final List<AbstractTask> buildOrder = buildPlan.getBuildOrder();
        assertThat(buildOrder)
                .hasSize(3);
        BuildOrderAssert.assertThat(buildOrder)
                .orderByPaths(asList("//:myotherTask", "//:mytask", "//:myotherTask2"));
        BuildOrderAssert.assertThat(buildOrder)
                .allResults(TaskResult.SUCCESS);
    }

    @Test
    public void dependsModifyOtherModule() throws YABuildException, IOException {
        final Project project = new Project(prepareProject("modify_task_in_other_module"));
        project.loadProject();
        final BuildPlan buildPlan = project.startTask("//:task2");

        assertThat(buildPlan.getResult())
                .isEqualTo(TaskResult.SUCCESS);
        final List<AbstractTask> buildOrder = buildPlan.getBuildOrder();
        assertThat(buildOrder)
                .hasSize(4);
        BuildOrderAssert.assertThat(buildOrder)
                .orderByPaths(asList("//module:task5", "//module:task4", "//:task1", "//:task2"));
        BuildOrderAssert.assertThat(buildOrder)
                .allResults(TaskResult.SUCCESS);
    }

    @Nested
    public class Inputs {
        @Test
        public void modifyInputs() throws YABuildException, IOException {
            final Project project = new Project(prepareProject("input_string"));
            project.loadProject();
            final BuildPlan buildPlan = project.startTask("//:task2");

            assertThat(buildPlan.getResult())
                    .isEqualTo(TaskResult.SUCCESS);
            final List<AbstractTask> buildOrder = buildPlan.getBuildOrder();
            assertThat(buildOrder)
                    .hasSize(1);
            BuildOrderAssert.assertThat(buildOrder)
                    .orderByPaths(asList("//:task2"));
            BuildOrderAssert.assertThat(buildOrder)
                    .allResults(TaskResult.SUCCESS);
        }

        @Test
        public void inputFiles() throws YABuildException, IOException {
            final Project project = new Project(prepareProject("input_files"));
            project.loadProject();
            project.setDebug(true);

            // run 1
            BuildPlan buildPlan = project.executeTask("//:task1");

            List<AbstractTask> buildOrder = buildPlan.getBuildOrder();

            assertThat(buildOrder)
                    .hasSize(1);
            BuildOrderAssert.assertThat(buildOrder)
                    .orderByPaths(asList("//:task1"));

            assertThat(buildPlan.getResult())
                    .isEqualTo(TaskResult.SUCCESS);

            BuildOrderAssert.assertThat(buildOrder)
                    .allResults(TaskResult.SUCCESS);

            // run 2
            buildPlan = project.executeTask("//:task1");

            buildOrder = buildPlan.getBuildOrder();

            assertThat(buildOrder)
                    .hasSize(1);
            BuildOrderAssert.assertThat(buildOrder)
                    .orderByPaths(asList("//:task1"));

            assertThat(buildPlan.getResult())
                    .isEqualTo(TaskResult.UPTODATE);

            BuildOrderAssert.assertThat(buildOrder)
                    .allResults(TaskResult.UPTODATE);
        }
    }

    @Nested
    public class TaskInTaskTests {
        @Test
        void taskInTask() throws YABuildException, IOException {
            final Project project = new Project(prepareProject("task_in_task"));
            project.loadProject();

            final BuildPlan buildPlan = project.startTask("//:task1");

            assertThat(buildPlan.getResult())
                    .isEqualTo(TaskResult.SUCCESS);
        }
    }

    private File prepareProject(String testProject) throws YABuildException, IOException, IOException {
        final File prj = tempDir.resolve("prj").toFile();
        FileUtils.copyDirectory(getTestProject(testProject), prj);
        return prj;
    }

    private static File getTestProject(String testProject) throws YABuildException, IOException {
        return new File("src/test/resources/projects/", testProject);
    }
}
