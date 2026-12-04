package com.github.kostyasha.yabuild.plugins.project

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.build.BuildPlan

/**
 * Project level plugin. For example:
 * - notifications plugins.
 */
abstract class ProjectPlugin(@JvmField protected val project: Project?) {
    internal var executionLoader: ClassLoader = javaClass.classLoader

    // name of this service if it needs to be bind to DSL file, so user can access it.
    private var pluginName: String? = null
    open val name: String? get() = pluginName

    open fun setName(name: String?): ProjectPlugin {
        pluginName = name
        return this
    }

    /**
     * Project service may want to contribute to Module services.
     * i.e. Project stores modules, which store tasks.
     */
    abstract fun apply(module: Module?)

    /** Called on the build command's thread before the plan is executed. */
    open fun buildStarted(plan: BuildPlan) = Unit

    /** Called after execution, including a failed plan or an exception from its executor. */
    open fun buildFinished(plan: BuildPlan, failure: Throwable?) = Unit
}
