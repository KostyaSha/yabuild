package com.github.kostyasha.yabuild.dsl;


import com.github.kostyasha.yabuild.api.module.Module;

import java.util.Map;

/**
 * DSL syntax for module plugin definition.
 */
public class ModulePluginsSpec extends GroovySpec {
    private final Module module;
//    ArrayList<ModulePluginSpec> pluginSpecs = new ArrayList<>();

    public ModulePluginsSpec(Module module) {
        this.module = module;
    }

    /**
     * We must initialise plugin ahead, because it may be used further.
     * @param args
     */
    public Object init(Map<String, Object> args) {
        return module.initPlugin(args);
    }

}
