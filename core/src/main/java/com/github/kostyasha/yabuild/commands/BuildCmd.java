package com.github.kostyasha.yabuild.commands;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.build.BuildPlan;
import com.github.kostyasha.yabuild.build.ParallelBuildPlanExecutor;
import picocli.CommandLine;

import java.io.File;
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

    @CommandLine.Spec
    private CommandLine.Model.CommandSpec spec;

    @Override
    public Integer call() {
        if (jobs < 1) throw new CommandLine.ParameterException(spec.commandLine(), "--jobs must be positive");
        System.out.println("Running task: " + taskPath);

        final File projectDir = new File(projectPath);
        final Project project = new Project(projectDir.getAbsoluteFile());
        if (jobs > 1) project.setBuildPlanExecutor(new ParallelBuildPlanExecutor(project.getTaskExecutor(), jobs));
        project.getTaskExecutor().setExplain(explain);
        project.loadProject();
        final BuildPlan buildPlan = project.startTask(taskPath);
        if (buildPlan.getResult() == TaskResult.FAIL) {
            System.out.println("Build failed!");
            return CommandLine.ExitCode.SOFTWARE;
        }
        return CommandLine.ExitCode.OK;
    }
}
