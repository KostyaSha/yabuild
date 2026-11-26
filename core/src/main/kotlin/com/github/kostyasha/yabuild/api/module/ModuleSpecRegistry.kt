package com.github.kostyasha.yabuild.api.module

import com.github.kostyasha.yabuild.dsl.ModuleSpec
import java.util.HashMap

/**
 * Register objects loaded from files.
 * For first steps we need only part of information stored here,
 * so we didn't materialize redundant objects.
 */
open class ModuleSpecRegistry() {
    var modules: HashMap<String, ModuleSpec> = HashMap()

    open fun register(path: String, moduleSpec: ModuleSpec) {
        modules.put(path, moduleSpec)
    }

    open fun get(path: String?): ModuleSpec? {
        require(modules.containsKey(path)) { "Project path '" + path + "' is missing" }
        return modules.get(path)
    }

    open val moduleSpecs: MutableMap<String, ModuleSpec>
        get() = modules
}
