package com.github.kostyasha.yabuild.tasks.idea;

import java.io.Serial;

/**
 * legacy compatibility with mbuild2 which references modules as tasks.
 * TODO: replace with IdeaModuleDependency after migrating from mbuild2.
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
