package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.module.SourceScope
import com.github.kostyasha.yabuild.api.module.SourceScopeKind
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
            val classpath = (listOf(classes) + scope.resources.map(base::resolve) + libraries(base))
                .joinToString(File.pathSeparator) { it.path }
            runTool(base, "java", listOf(
                "-ea", "-cp", classpath, "org.junit.platform.console.ConsoleLauncher", "execute",
                "--disable-banner", "--disable-ansi-colors", "--details=summary", "--fail-if-no-tests",
                "--include-classname=.*", "--scan-class-path=${classes.path}"
            ))
        } catch (e: IOException) {
            throw YABuildException("JUnit tests failed in ${module.getPath()}: ${e.message}", e)
        }
    }

    private companion object {
        val conventionalTest = SourceScope(
            "test", SourceScopeKind.TEST, listOf("src/test/java"), listOf("src/test/kotlin"), listOf("src/test/resources")
        )
    }
}
