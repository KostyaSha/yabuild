package com.github.kostyasha.yabuild.api.module

import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy
import com.github.kostyasha.yabuild.api.isolation.withContextLoader
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin
import com.github.kostyasha.yabuild.plugins.module.ModulePluginInstance
import java.net.URL

open class ClassModulePluginInstance private constructor(
    bindAs: String?, private val pluginId: String?, private val type: Class<*>?,
    private val classes: Set<URL>, module: Module?
) : ModulePluginInstance(bindAs, module) {

    constructor(bindAs: String?, pluginId: String?, classes: MutableSet<URL>, module: Module?) :
        this(bindAs, pluginId, null, classes, module)

    constructor(bindAs: String?, pluginClass: Class<*>, classes: MutableSet<URL>, module: Module?) :
        this(bindAs, pluginClass.name, pluginClass, classes, module)

    var isolation: ClassLoadingPolicy? = null
    var plugin: ModulePlugin? = null

    override val modulePlugin: ModulePlugin
        @Synchronized get() {
            plugin?.let { return it }
            val owner = requireNotNull(pluginModule)
            val name = requireNotNull(pluginId) { "Missing module plugin implementation class" }
            val policy = isolation ?: owner.isolation ?: owner.project.configuredIsolation
                ?: if (classes.isEmpty()) IsolationMode.NONE else IsolationMode.CLASSLOADER
            val loader = owner.project.implementationLoader(policy, owner, name, type, classes.toList())
            return withContextLoader(loader) {
                try {
                    val implementation = loader.loadClass(name).asSubclass(ModulePlugin::class.java)
                    implementation.getConstructor(String::class.java, Module::class.java)
                        .newInstance(bindAs ?: name, owner).also {
                            it.executionLoader = loader
                            plugin = it
                        }
                } catch (e: ReflectiveOperationException) {
                    throw YABuildException("Cannot create module plugin $name in ${owner.getPath()}", e)
                }
            }
        }

}
