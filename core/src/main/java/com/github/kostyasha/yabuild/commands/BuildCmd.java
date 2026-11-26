package com.github.kostyasha.yabuild.commands;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.build.BuildPlan;
import com.github.kostyasha.yabuild.build.ParallelBuildPlanExecutor;
import com.github.kostyasha.yabuild.logging.BuildConsoleAppender;
import com.github.kostyasha.yabuild.logging.ConsoleBuildLogger;
import com.github.kostyasha.yabuild.logging.ConsoleMode;
import picocli.CommandLine;

import java.io.File;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.Callable;

@CommandLine.Command(name = "build",
        mixinStandardHelpOptions = true,
        description = "Starts build of selected task")
public class BuildCmd implements Callable<Integer> {
    @CommandLine.Parameters(description = "Full path of a task.")
    private String taskPath;

    @CommandLine.Option(names = {"-p", "--projectPath"}, description = "Project root")
    private String projectPath = "";

    @CommandLine.Option(names = "--explain", description = "Show why each task runs or is up to date")
    private boolean explain;

    @CommandLine.Option(names = {"-j", "--jobs"}, paramLabel = "N",
            description = "Maximum parallel tasks (default: 1, sequential)")
    private int jobs = 1;

    @CommandLine.Option(names = "--console", description = "Console output: ${COMPLETION-CANDIDATES} (default: auto)")
    private ConsoleMode console = ConsoleMode.auto;

    @CommandLine.Option(names = "--log-file", paramLabel = "PATH", description = "Append plain build output to this UTF-8 file")
    private Path logFile;

    @CommandLine.Spec
    private CommandLine.Model.CommandSpec spec;

    @Override
    public Integer call() throws Exception {
        if (jobs < 1) throw new CommandLine.ParameterException(spec.commandLine(), "--jobs must be positive");
        boolean interactive = console.interactive(System.console() != null, System.getenv("CI"), System.getenv("TERM"));
        try (Writer file = logFile == null ? null : Files.newBufferedWriter(logFile, StandardCharsets.UTF_8,
                     StandardOpenOption.CREATE, StandardOpenOption.APPEND);
             ConsoleBuildLogger logger = new ConsoleBuildLogger(new OutputStreamWriter(System.out, StandardCharsets.UTF_8), interactive, file);
             AutoCloseable diagnostics = BuildConsoleAppender.bind(logger)) {
            Project project = new Project(new File(projectPath).getAbsoluteFile(), logger);
            project.logln("Running task: ", taskPath);
            if (jobs > 1) project.setBuildPlanExecutor(new ParallelBuildPlanExecutor(project.getTaskExecutor(), jobs));
            project.getTaskExecutor().setExplain(explain);
            try {
                project.loadProject();
                BuildPlan plan = project.startTask(taskPath);
                if (plan.getResult() != TaskResult.FAIL) return CommandLine.ExitCode.OK;
                project.logln("Build failed!");
            } catch (RuntimeException e) {
                project.logln("Build failed: ", e);
                throw e;
            } finally {
                project.getPrintStream().flush();
            }
            return CommandLine.ExitCode.SOFTWARE;
        }
    }
}
