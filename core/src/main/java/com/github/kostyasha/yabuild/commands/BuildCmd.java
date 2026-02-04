package com.github.kostyasha.yabuild.commands;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.build.BuildPlan;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import picocli.CommandLine;

import java.io.File;

@CommandLine.Command(name = "build",
//        mixinStandardHelpOptions = true,
        description = "Starts build of selected task")
public class BuildCmd implements Runnable {
    @CommandLine.Parameters(description = "Full path of a task.")
    private String taskPath;

    @CommandLine.Option(names = {"-p", "--projectPath"}, description = "Project root")
    private String projectPath = "";

    @Override
    public void run() {
        System.out.println("Running task: " + taskPath);

        final File projectDir = new File(projectPath);
        try {
            final Project project = new Project(projectDir.getAbsoluteFile());
            project.loadProject();
            final BuildPlan buildPlan = project.startTask(taskPath);
            if (buildPlan.getResult() != TaskResult.SUCCESS) {
                System.out.println("Build failed!");
                System.exit(1);
            }
        } catch (YABuildException e) {
            throw new RuntimeException(e);
        }

    }
}
