package com.github.kostyasha.yabuild.plugins.groovy_config;

import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin;
import com.github.kostyasha.yabuild.plugins.module.ModulePluginInstance;

public class GroovyConfigModulePluginInstance extends ModulePluginInstance {
    GroovyConfigModulePlugin plugin;

    public GroovyConfigModulePluginInstance(String bindAs, Module pluginModule) {
        super(bindAs, pluginModule);
    }

    @Override
    public ModulePlugin getModulePlugin() {
        if (plugin == null) {
            plugin = new GroovyConfigModulePlugin(bindAs, pluginModule);
        }
        return plugin;
    }
}
