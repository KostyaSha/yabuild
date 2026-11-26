package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin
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

    @JvmOverloads
    fun init(type: Class<out ModulePlugin>, bindAs: String? = null, isolation: ClassLoadingPolicy? = null): Any? =
        module.initPlugin(mutableMapOf("pluginClass" to type, "bindAs" to bindAs, "isolation" to isolation))

    /**
     * We must initialise plugin ahead, because it may be used further.
     * @param args
     */
    open fun init(args: MutableMap<String, Any?>): Any? {
        return module.initPlugin(args)
    }
}
