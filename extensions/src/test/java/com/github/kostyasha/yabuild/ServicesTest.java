package com.github.kostyasha.yabuild;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.test.asserts.BuildOrderAssert;
import com.github.kostyasha.yabuild.build.BuildPlan;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class ServicesTest {
    static {
        System.setProperty("java.io.tmpdir", "target");
    }

    @TempDir
    Path tempDir;

    @Nested
    class Config {
        @Disabled
        @Test
        public void argDep() throws YABuildException, IOException {
            final Project project = new Project(prepareProject("config/getkey"));
            project.loadProject();
            project.setDebug(true);
            final BuildPlan buildPlan = project.startTask("//:input");

            assertThat(buildPlan.getResult()).isEqualTo(TaskResult.SUCCESS);
            final List<AbstractTask> buildOrder = buildPlan.getBuildOrder();

//            assertThat(buildOrder)
//                    .hasSize(1);
//            BuildOrderAssert.assertThat(buildOrder)
//                    .orderByPaths(asList(
//                            "//:out",
//                            "//:input-output",
//                            "//:task"));
            BuildOrderAssert.assertThat(buildOrder)
                    .allResults(TaskResult.SUCCESS);
            final AbstractTask lastTask = buildOrder.get(0);

            final Object output = lastTask.getOutput();
            assertThat(output).isNull();
        }
    }


    private File prepareProject(String testProject) throws YABuildException, IOException, IOException {
        final File prj = tempDir.resolve("prj").toFile();
        FileUtils.copyDirectory(getTestProject(testProject), prj);
        return prj;
    }

    private static File getTestProject(String testProject) throws YABuildException, IOException {
        return new File("src/test/resources/services/", testProject);
    }
}

