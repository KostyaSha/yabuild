package com.github.kostyasha.yabuild.api.io

import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.exceptions.YABuildException

interface InputProvider<T> {
    val provider: Any
        /**
         * If object is mutable, then we need to get real object.
         * I.e. TaskInstance may return any value.
         */
        get() = this

    /**
     * Called during task field initialization.
     * I.e. ProductsProvider needs replace TaskInstance with Products.
     */
    @Throws(YABuildException::class)
    fun onTaskInitialize() {
    }

    @Throws(YABuildException::class)
    fun get(): T?
}
