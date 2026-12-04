package com.github.kostyasha.yabuild.api

import java.nio.file.Path

/** A test task that can prepare a classpath for an external test runner. */
interface IdeTestTask {
    fun testSourceRoots(): List<Path>
    fun ideTestLibraries(): List<Path>
    fun prepareTestClasspath(classes: Path): List<Path>
}
