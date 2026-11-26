package com.github.kostyasha.yabuild;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.commands.CLI;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class TaskFailureLocationTest {
    @Task(version = 1)
    public static class BrokenTask extends AbstractTask {
        @Override public void doBuild() {
            throw new IllegalStateException("archive missing");
        }
    }

    @ParameterizedTest
    @CsvSource({
            "brokenGroovy, scripts/archive.groovy:2, false",
            "brokenGroovy, scripts/archive.groovy:2, true",
            "brokenKotlin, scripts/tasks.kts:6, false",
            "brokenKotlin, scripts/tasks.kts:6, true"
    })
    void reportsDeclarationInIncludedScript(String task, String location, boolean parallel,
            @TestResources(subdir = "projects/failure_location")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) throws Exception {
        var log = project.resolve("build.log");
        var args = new ArrayList<>(List.of("build", "-p", project.toString(), "--console=plain", "--log-file", log.toString()));
        if (parallel) args.addAll(List.of("--jobs", "4"));
        args.add("//:" + task);

        assertThat(CLI.getCommandLine().execute(args.toArray(String[]::new))).isNotZero();
        assertThat(Files.readAllLines(log)).contains("[//:" + task + "] Failed (declared at " + location
                + "): java.lang.IllegalStateException: archive missing");
    }
}
