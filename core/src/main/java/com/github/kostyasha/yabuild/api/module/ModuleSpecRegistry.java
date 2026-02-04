package com.github.kostyasha.yabuild.api.module;

import com.github.kostyasha.yabuild.dsl.ModuleSpec;

import java.util.HashMap;
import java.util.Map;

/**
 * Register objects loaded from files.
 * For first steps we need only part of information stored here,
 * so we didn't materialize redundant objects.
 */
public class ModuleSpecRegistry {
    HashMap<String, ModuleSpec> modules = new HashMap<>();

    public ModuleSpecRegistry() {
    }

    public void register(String path, ModuleSpec moduleSpec) {
        modules.put(path, moduleSpec);
    }

    public ModuleSpec get(String path)
    {
        if (!modules.containsKey(path))
        {
            throw new IllegalArgumentException("Project path '" + path + "' is missing");
        }
        return modules.get(path);
    }

    public Map<String, ModuleSpec> getModuleSpecs() {
        return modules;
    }
}
