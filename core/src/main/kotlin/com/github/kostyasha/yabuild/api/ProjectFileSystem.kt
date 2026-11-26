package com.github.kostyasha.yabuild.api

import java.io.File
import java.nio.file.FileSystem
import java.nio.file.FileSystems

/**
 * FileSystem where root is Project.
 * TODO for easy relative resolve of complex module paths.
 */
open class ProjectFileSystem(private val projectRoot: File?) {
    val fileSystem: FileSystem?

    init {
        fileSystem = FileSystems.getDefault()
    }
}
