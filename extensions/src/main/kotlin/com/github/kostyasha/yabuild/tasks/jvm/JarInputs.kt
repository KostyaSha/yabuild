package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.TaskPath
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.io.File

internal fun Module.jarProducts(tasks: List<String>): List<File> =
    tasks.map { reference ->
        val path = TaskPath.parse(this, reference).fullPath
        val product = project.moduleRegistry.getTask(path).output as? Product
            ?: throw YABuildException("Task $path must produce a JAR product")
        product.srcFile
    }

internal fun Module.jarClasspath(path: String): List<File> {
    val classpath = dir("").resolve(path)
    if (!classpath.isFile) throw YABuildException("Classpath file is missing: $classpath")
    return classpath.readText().trim().split(File.pathSeparator)
        .filter { it.isNotEmpty() }
        .map { dir("").resolve(it).absoluteFile }
}
