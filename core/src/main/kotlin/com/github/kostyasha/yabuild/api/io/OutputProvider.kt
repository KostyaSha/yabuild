package com.github.kostyasha.yabuild.api.io

interface OutputProvider<T> {
    fun get(): T?
}
