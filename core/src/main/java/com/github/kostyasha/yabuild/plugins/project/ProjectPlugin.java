package com.github.kostyasha.yabuild.plugins.project;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.module.Module;


/**
 * Project level plugin. For example:
 * - notifications plugins.
 */
public abstract class ProjectPlugin {
    protected final Project project;

    // name of this service if it needs to be bind to DSL file, so user can access it.
    private String name;

    public ProjectPlugin(Project project) {
        this.project = project;
    }

    public String getName() {
        return name;
    }

    public ProjectPlugin setName(String name) {
        this.name = name;
        return this;
    }

    /**
     * Project service may want to contribute to Module services.
     * i.e. Project stores modules, which store tasks.
     */
    public abstract void apply(Module module);
}
