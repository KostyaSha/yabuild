package com.github.kostyasha.yabuild.utils

open class DirContext(dirContext: String) : AutoCloseable {
    val oldUserDir: String

    init {
        oldUserDir = System.getProperty("user.dir")
        System.setProperty("user.dir", dirContext)
    }

    @Throws(Exception::class)
    override fun close() {
        System.setProperty("user.dir", oldUserDir)
    }
}
