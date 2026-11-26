package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy
import com.github.kostyasha.yabuild.api.isolation.withContextLoader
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

    /** Get the DSL of a plugin already bound in this module, including contributions from project services. */
    fun <T : Any> named(name: String, type: Class<T>): T {
        val plugin = requireNotNull(module.findModulePlugin(name)) { "No plugin '$name' in ${module.getPath()}" }
        val dsl = withContextLoader(plugin.executionLoader) { plugin.DSL }
        require(type.isInstance(dsl)) { "Plugin '$name' in ${module.getPath()} does not expose ${type.name}" }
        return type.cast(dsl)
    }

    /** Apply a plugin registered under META-INF/yabuild/module-plugins on the build classpath. */
    @JvmOverloads
    fun apply(id: String, isolation: ClassLoadingPolicy? = null): Any? {
        require(id.matches(Regex("[a-zA-Z][a-zA-Z0-9_.-]*"))) { "Invalid module plugin ID '$id'" }
        module.findModulePlugin(id)?.let { return withContextLoader(it.executionLoader) { it.DSL } }
        val loader = Thread.currentThread().contextClassLoader
        val implementation = loader.getResourceAsStream("META-INF/yabuild/module-plugins/$id")
            ?.bufferedReader()?.use { it.readText().trim() }
            ?: throw IllegalArgumentException("Unknown module plugin '$id'")
        return init(loader.loadClass(implementation).asSubclass(ModulePlugin::class.java), id, isolation)
    }

    /**
     * We must initialise plugin ahead, because it may be used further.
     * @param args
     */
    open fun init(args: MutableMap<String, Any?>): Any? {
        return module.initPlugin(args)
    }
}
