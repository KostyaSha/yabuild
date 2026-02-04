package com.github.kostyasha.yabuild.api;

import com.github.kostyasha.yabuild.api.module.Module;

public class TaskDependency {
    private final Module contextModule;
    private final String task;

    public TaskDependency(Module contextModule, String task) {
        this.contextModule = contextModule;
        this.task = task;
    }

    public Module getContextModule() {
        return contextModule;
    }

    public String getTask() {
        return task;
    }
}
