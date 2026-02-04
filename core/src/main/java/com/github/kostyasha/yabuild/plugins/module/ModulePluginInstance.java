package com.github.kostyasha.yabuild.plugins.module;

import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.dsl.ModulePluginSpec;

/**
 * Contains information for later module plugin initialisation.
 */
public abstract class ModulePluginInstance {
    //    public final String name;
//    public final String module;
//    public final String task;
//    public final String pluginId;
    public final String bindAs;

    protected final Module pluginModule;

    public ModulePluginInstance(String bindAs, Module pluginModule) {
        this.bindAs = bindAs;
        this.pluginModule = pluginModule;
    }

    public ModulePluginInstance(ModulePluginSpec pluginSpec,
                                Module pluginModule) {
//        name = pluginSpec.name;
//        module = pluginSpec.module;
//        task = pluginSpec.task;
//        pluginId = pluginSpec.pluginId;
        bindAs = pluginSpec.bindAs;
        this.pluginModule = pluginModule;
    }

    public String getBindAs() {
        return bindAs;
    }

    public Object getDSL() {
        return getModulePlugin().getDSL();
    }

    public abstract ModulePlugin getModulePlugin();

    public void buildModule() {
//        pluginModule.buildTask(task);

    }

}
