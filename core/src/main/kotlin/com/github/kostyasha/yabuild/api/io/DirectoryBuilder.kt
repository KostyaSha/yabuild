package com.github.kostyasha.yabuild.api.io

import com.github.kostyasha.yabuild.api.module.Module

open class DirectoryBuilder(contextModule: Module, dir: String) {
    @Transient
    private val contextModule: Module
    private val dir: String

    init {
        this.contextModule = contextModule
        this.dir = dir
    }

    open fun get(): DirectoryProvider {
        return DirectoryProvider(contextModule, dir)
    }
}
