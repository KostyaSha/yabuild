package com.github.kostyasha.yabuild.api.module

import com.github.kostyasha.yabuild.plugins.module.ModulePlugin
import com.github.kostyasha.yabuild.plugins.module.ModulePluginInstance
import com.github.kostyasha.yabuild.plugins.module.TasksModulePlugin
import com.github.kostyasha.yabuild.plugins.module.TasksModulePlugin.TasksDSL

/**
 * Created from object.
 */
open class TasksModulePluginInstance(name: String?, module: Module?, tasks: TasksModulePlugin) :
    ModulePluginInstance(name, module) {
    private val tasks: TasksModulePlugin

    init {
        this.tasks = tasks
    }

    override val modulePlugin: ModulePlugin get() {
        return tasks
    }

    override val DSL: TasksDSL get() {
        return tasks.DSL
    }
}
