package com.github.kostyasha.yabuild.dsl;

import java.util.Map;

/**
 * DSL definition of module plugin.
 */
public class ModulePluginSpec extends GroovySpec {

    public final String name;
    public final String task;
    public final String pluginId;
    public final String bindAs;
    public final String module;

    public ModulePluginSpec(Map<String, String> arg) {
        name = arg.get("name");
        task = arg.get("task");
        module = arg.get("module");
        pluginId = arg.get("pluginId");
        bindAs = arg.get("bindAs");
    }


}
