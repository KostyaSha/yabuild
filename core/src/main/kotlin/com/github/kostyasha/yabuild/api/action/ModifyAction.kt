package com.github.kostyasha.yabuild.api.action

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.dsl.ScriptActions

open class ModifyAction(contextModule: Module?, taskPath: String, modifyClosure: Any) :
    Action<Project> {
    private val contextModule: Module?
    private val taskPath: String
    private val modifyClosure: Any

    /**
     * We need remember module to know full path for dependency.
     *
     * @param contextModule context of modification.
     */
    init {
        this.contextModule = contextModule
        this.taskPath = taskPath
        this.modifyClosure = modifyClosure
    }

    override fun apply(project: Project) {
        val taskInstance = project.moduleRegistry.getTaskInstance(taskPath)

        val taskSpec = taskInstance.taskSpec
        checkNotNull(taskSpec) { "Task spec must exist for: " + taskInstance.taskName }

        taskSpec.setContextModule(contextModule)
        ScriptActions.invoke(modifyClosure, taskSpec)
    }
}
