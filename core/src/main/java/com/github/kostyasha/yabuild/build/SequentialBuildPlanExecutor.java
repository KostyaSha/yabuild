package com.github.kostyasha.yabuild.build;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.exceptions.TaskFailure;

import static com.diogonunes.jcolor.Ansi.colorize;


/**
 * Each task processes one by one.
 * 1. TODO? execute doFirst()
 * 3. prepare task inputs
 * 4. check UP-TO date status
 * 5. TODO? execute doLast()
 */
public class SequentialBuildPlanExecutor extends BuildPlanExecutor {
//    private static final Logger log = LoggerFactory.getLogger(SequentialBuildPlanExecutor.class);

    public SequentialBuildPlanExecutor(TaskExecutor taskExecutor) {
        super(taskExecutor);
    }

    public void execute(BuildPlan buildPlan) {
        buildPlan.start();
        TaskResult buildPlanResult = TaskResult.FAIL;

        try {
            for (AbstractTask task : buildPlan.getBuildOrder()) {
                getTaskExecutor().execTask(task);
                if (buildPlanResult.getOrdinal() < task.getResult().getOrdinal()) {
                    buildPlanResult = task.getResult();
                }
            }
        } catch (TaskFailure | InterruptedException e) {
            buildPlanResult = TaskResult.FAIL;
        } finally {
            buildPlan.setResult(buildPlanResult);
            buildPlan.end();
        }
    }
}
