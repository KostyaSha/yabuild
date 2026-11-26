package com.github.kostyasha.yabuild.api

import com.github.kostyasha.yabuild.dsl.ModuleSpec

open class Plugin(id: String?) {
    private val id: String?

    init {
        this.id = id
    }

    open fun apply(project: ModuleSpec?) {
    }
}
