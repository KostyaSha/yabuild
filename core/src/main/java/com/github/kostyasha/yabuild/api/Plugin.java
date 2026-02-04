package com.github.kostyasha.yabuild.api;

import com.github.kostyasha.yabuild.dsl.ModuleSpec;

public class Plugin {
    private final String id;

    public Plugin(String id) {
        this.id = id;
    }

    public void apply(ModuleSpec project)
    {

    }
}
