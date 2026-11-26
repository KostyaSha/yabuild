package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy
import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin

/**
 * Info about service that we want to contribute.
 * If it has name, then name is exposed as variable into project.
 */
open class ServiceEntry {
    var isolation: ClassLoadingPolicy? = null

    private var pluginClass: Class<out ProjectPlugin>? = null
    open val clazz: Class<out ProjectPlugin>? get() = pluginClass

    //    public void methodMissing(String name, Object arg) {
    open var named: String? = null

    open fun setClass(clazz: Class<out ProjectPlugin>?) {
        pluginClass = clazz
    }

    open fun named(named: String?) {
        this.named = named
    }

    ////        log.debug("test");
    //    }
}
