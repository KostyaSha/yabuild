package com.github.kostyasha.yabuild.build;

/**
 * TODO add task listeners.
 * TODO collect tasks statistics.
 */
public abstract class BuildPlanExecutor {
//    private static final Logger log = LoggerFactory.getLogger(BuildPlanExecutor.class);

    private final TaskExecutor taskExecutor;

    public BuildPlanExecutor(TaskExecutor taskExecutor) {
        this.taskExecutor = taskExecutor;
    }

    public TaskExecutor getTaskExecutor() {
        return taskExecutor;
    }

    public abstract void execute(BuildPlan buildPlan);
}
