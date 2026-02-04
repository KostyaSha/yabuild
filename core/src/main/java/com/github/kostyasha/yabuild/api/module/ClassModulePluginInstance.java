package com.github.kostyasha.yabuild.api.module;

import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin;
import com.github.kostyasha.yabuild.plugins.module.ModulePluginInstance;
import org.codehaus.plexus.classworlds.realm.ClassRealm;
import org.codehaus.plexus.classworlds.realm.DuplicateRealmException;

import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.util.Set;

public class ClassModulePluginInstance extends ModulePluginInstance {
    private final String pluginId;
    private final Set<URL> classes;

    ModulePlugin plugin;

    public ClassModulePluginInstance(String bindAs,
                                     String pluginId,
                                     Set<URL> classes,
                                     Module module) {
        super(bindAs, module);
        this.pluginId = pluginId;
        this.classes = classes;
    }

    public ClassModulePluginInstance(String bindAs, Class pluginClass,
                                     Set<URL> classes, Module module) {
        super(bindAs, module);
        this.pluginId = pluginClass.getName();
        this.classes = classes;
    }

    @Override
    public ModulePlugin getModulePlugin() {
        if (plugin == null) {
            try {
                ClassRealm pluginRealm = pluginModule.getProject().getClassWorld().newRealm(pluginId, pluginModule.getRealm());
                classes.forEach(pluginRealm::addURL);
                pluginRealm.importFromParent("*");
                ClassLoader old = Thread.currentThread().getContextClassLoader();
                try {
//                    pluginRealm.loadClassFromImport()
                    Thread.currentThread().setContextClassLoader(pluginRealm);
//                    pluginRealm.importFrom(pluginId, pluginId);

                    Class<?> aClass = pluginRealm.loadClass(pluginId);
                    plugin = (ModulePlugin) aClass.getDeclaredConstructor(String.class, Module.class).newInstance(pluginId, pluginModule);

                } catch (ClassNotFoundException | InvocationTargetException |
                         InstantiationException | IllegalAccessException |
                         NoSuchMethodException e) {
                    throw new YABuildException(e);
                } finally {
                    Thread.currentThread().setContextClassLoader(old);
                }
            } catch (DuplicateRealmException e) {
                throw new YABuildException(e);
            }
        }

        return plugin;
    }

    @Override
    public Object getDSL() {
        return getModulePlugin().getDSL();
    }
}
