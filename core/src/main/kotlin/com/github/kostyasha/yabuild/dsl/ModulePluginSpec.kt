package com.github.kostyasha.yabuild.dsl

/**
 * DSL definition of module plugin.
 */
open class ModulePluginSpec(arg: MutableMap<String, String>) : GroovySpec() {
    @JvmField
    val name: String?
    @JvmField
    val task: String?
    @JvmField
    val pluginId: String?
    @JvmField
    val bindAs: String?
    @JvmField
    val module: String?

    init {
        name = arg.get("name")
        task = arg.get("task")
        module = arg.get("module")
        pluginId = arg.get("pluginId")
        bindAs = arg.get("bindAs")
    }
}
