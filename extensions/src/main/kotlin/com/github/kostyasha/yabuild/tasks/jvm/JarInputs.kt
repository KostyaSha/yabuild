package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.TaskPath
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.io.File

internal fun Module.jarInputPath(file: File): String {
    val path = file.absoluteFile.normalize()
    val root = project.projectDir.absoluteFile.normalize()
    val base = dir("").absoluteFile.normalize()
    return (if (path.startsWith(root) && base.startsWith(root)) path.relativeTo(base) else path).invariantSeparatorsPath
}

internal fun Module.jarProducts(tasks: List<String>): List<File> =
    tasks.flatMap { reference ->
        val path = TaskPath.parse(this, reference).fullPath
        when (val output = project.moduleRegistry.getTask(path).output) {
            is Product -> listOf(output.srcFile)
            is ProductsProvider -> output.get().map { it.srcFile }
            is List<*> -> output.map {
                (it as? Product)?.srcFile ?: throw YABuildException("Task $path must produce JAR products")
            }
            else -> throw YABuildException("Task $path must produce JAR products")
        }
    }

internal fun Module.jarClasspath(path: String): List<File> {
    val classpath = dir("").resolve(path)
    if (!classpath.isFile) throw YABuildException("Classpath file is missing: $classpath")
    return classpath.readText().trim().split(File.pathSeparator)
        .filter { it.isNotEmpty() }
        .map { dir("").resolve(it).absoluteFile }
}
