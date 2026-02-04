package com.github.kostyasha.yabuild.plugins.module;


import com.github.kostyasha.yabuild.api.module.Module;

public class ModulePlugin {
    /**
     * How plugin is accessed in the DSL file i.e. "tasks".
     */
    protected final String name;

    /**
     * Module which this plugin belong to.
     */
    protected final Module module;

    public ModulePlugin(String name, Module module) {
        this.name = name;
        this.module = module;
    }

    public String getName() {
        return name;
    }

    /**
     * Plugin may or not return an DSL object.
     * @return Object that is exposed into user DSL file.
     */
    public Object getDSL() {
        return null;
    }
}
