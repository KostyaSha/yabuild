package com.github.kostyasha.yabuild.plugins.module

import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.isolation.withContextLoader
import com.github.kostyasha.yabuild.dsl.ModulePluginSpec

/**
 * Contains information for later module plugin initialisation.
 */
abstract class ModulePluginInstance {
    //    public final String name;
    //    public final String module;
    //    public final String task;
    //    public final String pluginId;
    @JvmField
    val bindAs: String?

    @JvmField
    protected val pluginModule: Module?

    constructor(bindAs: String?, pluginModule: Module?) {
        this.bindAs = bindAs
        this.pluginModule = pluginModule
    }

    constructor(
        pluginSpec: ModulePluginSpec,
        pluginModule: Module?
    ) {
//        name = pluginSpec.name;
//        module = pluginSpec.module;
//        task = pluginSpec.task;
//        pluginId = pluginSpec.pluginId;
        bindAs = pluginSpec.bindAs
        this.pluginModule = pluginModule
    }

    open val DSL: Any?
        get() = modulePlugin?.let { withContextLoader(it.executionLoader) { it.DSL } }

    abstract val modulePlugin: ModulePlugin?

    open fun buildModule() {
//        pluginModule.buildTask(task);
    }
    open fun getBindAs() = bindAs

}
