package com.github.kostyasha.yabuild.api

import java.nio.file.Path

/** A JVM application task that supplies sources and libraries to an IDE. */
interface IdeApplicationTask {
    fun ideApplicationSourceRoots(): List<Path>
    fun ideApplicationClasspathTasks(): List<String>
    fun ideApplicationLibraries(): List<Path>
}
