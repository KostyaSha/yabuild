package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.dsl.kts.TasksDsl
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.io.File
import java.io.IOException
import java.nio.file.Files

fun TasksDsl.junit(name: String, configure: JvmCompileSpec.() -> Unit = {}): TaskInstance =
    register(name, JUnitTask::class, JvmCompileSpec::class, configure)

/** Compiles the module's tests and runs them in a separate JUnit Platform JVM. */
@Task(JvmCompileSpec::class)
class JUnitTask : JvmSourceTask() {
    override val isAlwaysRun get() = true

    override fun doBuild() {
        val module = getModule()
        val scope = sourceScope?.let(module::sourceScope) ?: module.sourceScopes["test"] ?: conventionalTest
        val base = module.dir("").absoluteFile
        val classes = dir("classes").absoluteFile
        try {
            if (!classes.deleteRecursively()) throw IOException("Cannot clear test classes in $classes")
            Files.createDirectories(classes.toPath())
            compileSources(base, classes, scope, requireSources = true)
        } catch (e: IOException) {
            throw YABuildException("JUnit tests failed in ${module.getPath()}: ${e.message}", e)
        }
        runJUnit(module, getFullPath(), base, javaHome, classes, scope.resources.map(base::resolve) + libraries(base))
    }
}

internal fun runJUnit(module: Module, task: String, base: File, javaHome: String, classes: File, libraries: List<File>) {
    val classpath = (listOf(classes) + libraries).distinct().joinToString(File.pathSeparator) { it.path }
    val arguments = listOf(
        "org.junit.platform.console.ConsoleLauncher", "execute",
        "--disable-banner", "--disable-ansi-colors", "--details=summary", "--fail-if-no-tests",
        "--include-classname=.*", "--scan-class-path=${classes.path}"
    )
    try {
        val logger = module.project.buildLogger
        if (logger.reportsTests()) {
            JUnitEvents(task, logger).run(base, javaHome, classpath, arguments)
        } else {
            runJdkTool(base, javaHome, "java", listOf("-ea", "-cp", classpath) + arguments)
        }
    } catch (e: IOException) {
        throw YABuildException("JUnit tests failed in ${module.getPath()}: ${e.message}", e)
    }
}
