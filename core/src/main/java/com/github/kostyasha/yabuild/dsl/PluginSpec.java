package com.github.kostyasha.yabuild.dsl;

import com.github.kostyasha.yabuild.api.Plugin;

import java.util.ArrayList;

public class PluginSpec extends GroovySpec {
    ArrayList plugins = new ArrayList<Plugin>();

    public void id(String pluginId) {
        plugins.add(new Plugin(pluginId));
    }
}
