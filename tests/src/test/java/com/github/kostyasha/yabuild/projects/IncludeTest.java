package com.github.kostyasha.yabuild.projects;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.build.BuildPlan;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import com.github.kostyasha.yabuild.test.asserts.BuildOrderAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

public class IncludeTest {

    @Test
    public void includeTest(@TestResources(subdir = "projects/include")
                            @TempDir(factory = TempDirResourcesFactory.class) Path tempDir) {
        final Project project = new Project(tempDir.toFile());
        project.loadProject();
//            final BuildPlan buildPlan = project.startTask("//:javac");
        final BuildPlan buildPlan = project.startTask("//:mytask");
        final List<AbstractTask> buildOrder = buildPlan.getBuildOrder();
        BuildOrderAssert.assertThat(buildOrder)
                .allResults(TaskResult.SUCCESS);
    }
}
