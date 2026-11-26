package com.github.kostyasha.yabuild.commands;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.build.ParallelBuildPlanExecutor;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ParallelBuildTest {
    @Test
    void preparesEachInputAsItsProducersFinish(@TestResources(subdir = "fixtures/parallel_interleaving")
                                               @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        assertThat(build(project, "consumer")).isZero();
        assertThat(Files.readString(project.resolve(".yabuild/consumer/result")))
                .isEqualTo("local,prepared-fast,slow,opaque");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void buildsTheParallelExampleWithEitherWorkerCount(int jobs, @TestResources(subdir = "projects/parallel")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        assertThat(CLI.getCommandLine().execute("build", "--jobs", Integer.toString(jobs), "-p", project.toString(), "//:consumer")).isZero();
        assertThat(Files.readString(project.resolve(".yabuild/consumer/result")))
                .isEqualTo("local,prepared-fast,slow,opaque");
    }

    @Test
    void failedProducerBlocksItsConsumer(@TempDir Path project) throws Exception {
        Files.writeString(project.resolve("yabuild_module.groovy"), """
                def broken = tasks.registerScripted('broken') {
                    file('started').text = 'yes'
                    throw new IllegalStateException('broken producer')
                }
                tasks.registerScripted('consumer', [broken]) { file('ran').text = 'unexpected' }
                """);
        assertThat(build(project, "consumer")).isNotZero();
        assertThat(project.resolve(".yabuild/broken/started")).exists();
        assertThat(project.resolve(".yabuild/consumer/ran")).doesNotExist();
    }

    @Test
    void reusesSequentialStateIncludingCachedProducerOutput(@TempDir Path project) throws Exception {
        Files.writeString(project.resolve("yabuild_module.groovy"), """
                import com.github.kostyasha.yabuild.api.*
                import com.github.kostyasha.yabuild.dsl.Task
                @Task(version = 1)
                class Echo extends AbstractTask {
                    @Input String message
                    @Output String output
                    void doBuild() { output = message }
                }
                def first = tasks.register('first', Echo) { message = 'hello' }
                tasks.register('consumer', Echo) { message = first }
                """);
        Project sequential = new Project(project.toFile());
        sequential.loadProject();
        assertThat(sequential.startTask("//:consumer").getResult()).isEqualTo(TaskResult.SUCCESS);

        Project parallel = new Project(project.toFile());
        parallel.setBuildPlanExecutor(new ParallelBuildPlanExecutor(parallel.getTaskExecutor(), 2));
        parallel.loadProject();
        var plan = parallel.startTask("//:consumer");
        assertThat(plan.getResult()).isEqualTo(TaskResult.UPTODATE);
        assertThat(plan.getLastTask().getOutput()).isEqualTo("hello");
    }

    private static int build(Path project, String task) {
        return CLI.getCommandLine().execute("build", "--jobs", "2", "-p", project.toString(), "//:" + task);
    }
}
