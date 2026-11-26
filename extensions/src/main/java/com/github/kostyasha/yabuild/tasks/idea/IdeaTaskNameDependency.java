package com.github.kostyasha.yabuild.tasks.idea;

import java.io.Serial;

/**
 * References an IDEA module by the task that produces it.
 * TODO: replace with IdeaModuleDependency once callers use module references.
 */
public class IdeaTaskNameDependency extends IdeaDependency {
    @Serial
    private static final long serialVersionUID = 1L;
    private final String modulePath;
    private final String taskName;

    public IdeaTaskNameDependency(String modulePath, String taskName, Scope scope, Boolean exported) {
        super(scope, exported);
        this.modulePath = modulePath;
        this.taskName = taskName;
    }

    public String getModulePath() {
        return modulePath;
    }

    public String getTaskName() {
        return taskName;
    }
}
