package com.github.kostyasha.yabuild.api

import com.github.kostyasha.yabuild.api.module.Module
import java.io.InvalidObjectException
import java.nio.file.Path

internal class TaskStatePaths(module: Module) {
    private val moduleDir = module.dir("").toPath().toAbsolutePath().normalize()
    private val projectDir = module.project.projectDir.toPath().toAbsolutePath().normalize()

    fun relative(source: String?): String? {
        val path = source?.let(Path::of)?.normalize() ?: return null
        if (!path.isAbsolute || !path.startsWith(projectDir) || !moduleDir.startsWith(projectDir)) return null
        return moduleDir.relativize(path).joinToString("/")
    }

    fun absolute(source: String): String {
        val path = Path.of(source)
        val resolved = moduleDir.resolve(path).normalize()
        if (path.isAbsolute || !resolved.startsWith(projectDir)) {
            throw InvalidObjectException("Invalid relative product path '$source'")
        }
        return resolved.toString()
    }

    interface Stream {
        val statePaths: TaskStatePaths
    }
}
