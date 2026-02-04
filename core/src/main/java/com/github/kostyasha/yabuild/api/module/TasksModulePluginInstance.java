package com.github.kostyasha.yabuild.api.module;

import com.github.kostyasha.yabuild.plugins.module.ModulePlugin;
import com.github.kostyasha.yabuild.plugins.module.ModulePluginInstance;
import com.github.kostyasha.yabuild.plugins.module.TasksModulePlugin;

/**
 * Created from object.
 */
public class TasksModulePluginInstance extends ModulePluginInstance {
    private final TasksModulePlugin tasks;

    public TasksModulePluginInstance(String name, Module module, TasksModulePlugin tasks) {
        super(name, module);
        this.tasks = tasks;
    }

    @Override
    public ModulePlugin getModulePlugin() {
        return tasks;
    }

    @Override
    public TasksModulePlugin.TasksDSL getDSL() {
        return tasks.getDSL();
    }
}
