package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.Plugin
import java.util.ArrayList

open class PluginSpec : GroovySpec() {
    var plugins: ArrayList<Plugin> = ArrayList()

    open fun id(pluginId: String?) {
        plugins.add(Plugin(pluginId))
    }
}
