package com.github.kostyasha.yabuild.api.module

import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin
import com.github.kostyasha.yabuild.plugins.module.ModulePluginInstance
import java.lang.reflect.InvocationTargetException
import java.net.URL
import java.util.function.Consumer
import org.codehaus.plexus.classworlds.realm.DuplicateRealmException

open class ClassModulePluginInstance : ModulePluginInstance {
    private val pluginId: String?
    private val classes: MutableSet<URL>

    var plugin: ModulePlugin? = null

    constructor(
        bindAs: String?,
        pluginId: String?,
        classes: MutableSet<URL>,
        module: Module?
    ) : super(bindAs, module) {
        this.pluginId = pluginId
        this.classes = classes
    }

    constructor(
        bindAs: String?, pluginClass: Class<*>,
        classes: MutableSet<URL>, module: Module?
    ) : super(bindAs, module) {
        this.pluginId = pluginClass.getName()
        this.classes = classes
    }

    override val modulePlugin: ModulePlugin? get() {
        if (plugin == null) {
            try {
                val pluginRealm = pluginModule!!.project.classWorld.newRealm(pluginId, pluginModule.realm)
                classes.forEach(Consumer { url: URL? -> pluginRealm.addURL(url) })
                pluginRealm.importFromParent("*")
                val old = Thread.currentThread().getContextClassLoader()
                try {
//                    pluginRealm.loadClassFromImport()
                    Thread.currentThread().setContextClassLoader(pluginRealm)

                    //                    pluginRealm.importFrom(pluginId, pluginId);
                    val aClass = pluginRealm.loadClass(pluginId)
                    plugin = aClass.getDeclaredConstructor(String::class.java, Module::class.java)
                        .newInstance(pluginId, pluginModule) as ModulePlugin
                } catch (e: ClassNotFoundException) {
                    throw YABuildException(e)
                } catch (e: InvocationTargetException) {
                    throw YABuildException(e)
                } catch (e: InstantiationException) {
                    throw YABuildException(e)
                } catch (e: IllegalAccessException) {
                    throw YABuildException(e)
                } catch (e: NoSuchMethodException) {
                    throw YABuildException(e)
                } finally {
                    Thread.currentThread().setContextClassLoader(old)
                }
            } catch (e: DuplicateRealmException) {
                throw YABuildException(e)
            }
        }

        return plugin
    }

    override val DSL: Any? get() {
        return modulePlugin!!.DSL
    }
}
