package com.github.kostyasha.yabuild.api.action

interface Action<T> {
    fun apply(type: T)
}
