package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.module.Module

/**
 * DSL syntax for module plugin definition.
 */
open class ModulePluginsSpec(module: Module) : GroovySpec() {
    private val module: Module

    //    ArrayList<ModulePluginSpec> pluginSpecs = new ArrayList<>();
    init {
        this.module = module
    }

    /**
     * We must initialise plugin ahead, because it may be used further.
     * @param args
     */
    open fun init(args: MutableMap<String, Any?>): Any? {
        return module.initPlugin(args)
    }
}
