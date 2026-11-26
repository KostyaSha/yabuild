package com.github.kostyasha.yabuild.commands;

import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class GraphCmdTest {
    @Test
    void printsFullPathsAndExpandsSharedDependenciesOnce(
            @TestResources(subdir = "projects/graph")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) {
        var output = new StringWriter();
        var errors = new StringWriter();
        var cli = CLI.getCommandLine().setOut(new PrintWriter(output)).setErr(new PrintWriter(errors));

        assertThat(cli.execute("graph", "-p", project.toString(), "//:dist")).isZero();
        assertThat(output.toString().lines()).containsExactly(
                "//:dist",
                "├── //:docs",
                "├── //:right",
                "│   └── //:shared [shared]",
                "│       └── //:leaf",
                "└── //lib:left",
                "    └── //:shared [shared]");
        assertThat(errors.toString()).doesNotContain("graph executed a task");

        output.getBuffer().setLength(0);
        assertThat(cli.execute("graph", "-p", project.toString(), "//:right")).isZero();
        assertThat(output.toString().lines()).containsExactly(
                "//:right",
                "└── //:shared",
                "    └── //:leaf");
    }

    @Test
    void reportsUnknownTaskOnStderr(
            @TestResources(subdir = "projects/graph")
            @TempDir(factory = TempDirResourcesFactory.class) Path project) {
        var output = new StringWriter();
        var errors = new StringWriter();
        var cli = CLI.getCommandLine().setOut(new PrintWriter(output)).setErr(new PrintWriter(errors));

        assertThat(cli.execute("graph", "-p", project.toString(), "//:missing"))
                .isEqualTo(CommandLine.ExitCode.USAGE);
        assertThat(output.toString()).isEmpty();
        assertThat(errors.toString()).contains("Unknown task: //:missing");
    }
}
