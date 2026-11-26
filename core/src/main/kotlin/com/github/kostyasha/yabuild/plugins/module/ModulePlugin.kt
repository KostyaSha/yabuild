package com.github.kostyasha.yabuild.plugins.module

import com.github.kostyasha.yabuild.api.module.Module

open class ModulePlugin(
    /**
     * How plugin is accessed in the DSL file i.e. "tasks".
     */
    @JvmField
    val name: String?,
    /**
     * Module which this plugin belong to.
     */
    @JvmField
    protected val module: Module?
) {
    internal var executionLoader: ClassLoader = javaClass.classLoader

    open val DSL: Any?
        /**
         * Plugin may or not return an DSL object.
         * @return Object that is exposed into user DSL file.
         */
        get() = null
    open fun getName() = name

}
