package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.testrunner.JUnitRunner
import com.github.kostyasha.testrunner.TestEvent
import com.github.kostyasha.yabuild.api.IdeTestTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.SelectableTestTask
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.SourceScope
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.dsl.kts.TasksDsl
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.logging.BuildEvent
import com.github.kostyasha.yabuild.tasks.input
import java.io.File
import java.io.IOException
import java.nio.file.Path
import java.util.function.Consumer

fun TasksDsl.junit(name: String, configure: JUnitSpec.() -> Unit = {}): TaskInstance =
    register(name, JUnitTask::class, JUnitSpec::class, configure)

/** Compiles the module's tests and runs them in a separate JUnit Platform JVM. */
@Task(JUnitSpec::class)
class JUnitTask : JvmSourceTask(), SelectableTestTask, IdeTestTask {
    @Input(required = false)
    private var selectedTest: String? = null

    override fun selectTest(id: String) {
        selectedTest = id
    }
    @Input(required = false)
    var parallelism: String? = null

    @Input(required = false)
    var forks: String? = null

    @Input(required = false)
    var reuseForks: Boolean? = null

    @Input
    private val testInputs = JUnitInputs(this) {
        val module = getModule()
        val base = module.dir("").absoluteFile
        val scope = testScope(module)
        val kotlin = kotlinSources(base, scope)
        mapOf(
            "javaSources" to javaSources(base, scope).map(::File),
            "kotlinSources" to kotlin.map(::File),
            "classpath" to testClasspath(base, scope),
            "kotlinCompilerClasspath" to if (kotlin.isEmpty()) emptyList() else compilerLibraries(base),
            "javaRuntime" to junitJavaInputs(base, javaHome)
        )
    }

    override val isAlwaysRun get() = selectedTest != null

    override fun testSourceRoots(): List<Path> {
        val module = getModule()
        val base = module.dir("").absoluteFile
        val scope = testScope(module, otherProperties?.get("sourceScope") as? String ?: sourceScope)
        return ideSourceRoots(scope.sources).map { base.resolve(it).toPath() }
    }

    override fun prepareTestClasspath(classes: Path): List<Path> {
        val module = getModule()
        val base = module.dir("").absoluteFile
        val scope = testScope(module)
        compileSources(base, classes.toFile(), scope, requireSources = true)
        return (listOf(classes) + testClasspath(base, scope).map(File::toPath)).distinct()
    }

    override fun ideTestLibraries(): List<Path> = libraries(getModule().dir("").absoluteFile).map(File::toPath)

    override fun doBuild() {
        val module = getModule()
        val scope = testScope(module)
        val base = module.dir("").absoluteFile
        val classes = dir("classes").absoluteFile
        try {
            classes.recreateJvmOutput()
            compileSources(base, classes, scope, requireSources = true)
        } catch (e: IOException) {
            throw YABuildException("JUnit tests failed in ${module.getPath()}: ${e.message}", e)
        }
        runJUnit(module, getFullPath(), base, javaHome, classes, testClasspath(base, scope),
            parallelism, forks, reuseForks, selectedTest)
    }

    private fun testScope(module: Module, name: String? = sourceScope): SourceScope =
        name?.let(module::sourceScope) ?: module.sourceScopes["test"] ?: conventionalTest

    private fun testClasspath(base: File, scope: SourceScope): List<File> =
        scope.resources.map(base::resolve) + libraries(base)
}

class JUnitSpec(task: TaskInstance) : JvmCompileSpec(task) {
    var parallelism by input(JUnitTask::parallelism, null)
    var forks by input(JUnitTask::forks, null)
    var reuseForks by input(JUnitTask::reuseForks, null)
}

internal fun runJUnit(
    module: Module, task: String, base: File, javaHome: String, classes: File, libraries: List<File>,
    parallelism: String?, forks: String?, reuseForks: Boolean?, selectedTest: String?
) {
    val threads = parallelism?.let { positiveJUnitInput("parallelism", it) }
    val workers = forks?.let { positiveJUnitInput("forks", it) } ?: 1
    val logger = module.project.buildLogger
    val reportsTests = logger.reportsTests()
    val java = jdkCommand(base, javaHome, "java", emptyList()).single()
    if (reportsTests) logger.emit(BuildEvent.Test(task, BuildEvent.Test.Kind.RUN_STARTED))
    var error: String? = null
    try {
        val events = Consumer<TestEvent> { event ->
            if (reportsTests) {
                logger.emit(event.toBuildEvent(task))
            } else if (event.kind() == TestEvent.Kind.OUTPUT) {
                logger.emit(BuildEvent.Message(task, event.value().removeSuffix("\n"), isError = event.extra() == "stderr"))
            }
        }
        val output = Consumer<String> { line -> logger.emit(BuildEvent.Message(task, line)) }
        val executable = File(java).toPath()
        val classpath = libraries.map(File::toPath)
        val exit = if (selectedTest == null) {
            JUnitRunner.run(executable, base.toPath(), classes.toPath(), classpath, threads, workers, reuseForks ?: true,
                events, output)
        } else {
            JUnitRunner.runSelected(executable, base.toPath(), classes.toPath(), classpath, threads, selectedTest,
                events, output)
        }
        if (exit != 0) throw IOException("Command exit code: $exit")
    } catch (e: IOException) {
        error = e.message
        throw YABuildException("JUnit tests failed in ${module.getPath()}: ${e.message}", e)
    } catch (e: InterruptedException) {
        error = "JUnit run interrupted"
        throw e
    } finally {
        if (reportsTests) {
            logger.emit(BuildEvent.Test(task, BuildEvent.Test.Kind.RUN_FINISHED, text = error))
        }
    }
}

private fun positiveJUnitInput(name: String, value: String): Int =
    value.toIntOrNull()?.takeIf { it > 0 }
        ?: throw YABuildException("JUnit $name must be a positive integer: $value")

private fun TestEvent.toBuildEvent(task: String): BuildEvent.Test {
    val kind = BuildEvent.Test.Kind.valueOf(kind().name)
    return BuildEvent.Test(
        task, kind, id(), parentId().ifEmpty { null }, name(), suite(),
        durationMillis = value().takeIf { kind == BuildEvent.Test.Kind.FINISHED }?.toLong(),
        text = value().takeIf { kind in setOf(BuildEvent.Test.Kind.OUTPUT, BuildEvent.Test.Kind.FAILED, BuildEvent.Test.Kind.SKIPPED) },
        details = extra().takeIf { kind == BuildEvent.Test.Kind.FAILED },
        stderr = kind == BuildEvent.Test.Kind.OUTPUT && extra() == "stderr",
        // Fork prefixes make the event tree unique. JUnit selectors use the original ID.
        selector = if (kind == BuildEvent.Test.Kind.STARTED && !suite()) id().dropWhile { it != '[' } else null
    )
}
