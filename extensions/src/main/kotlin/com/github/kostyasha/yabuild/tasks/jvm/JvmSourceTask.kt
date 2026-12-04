package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.module.SourceScope
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.tasks.java.JavacTask
import com.github.kostyasha.yabuild.utils.OsUtils
import java.io.File

abstract class JvmSourceTask : AbstractTask() {
    @Input(required = false)
    lateinit var sources: List<String>

    @Input(required = false)
    var sourceScope: String? = null

    /** Task paths that provide one or more JARs. Declare the same tasks as dependencies. */
    @Input(required = false, taskPaths = true)
    var moduleJars: List<String> = emptyList()

    @Input(required = false)
    var classpath: List<String> = emptyList()

    /** A file containing additional classpath entries separated by the platform path separator. */
    @Input(required = false)
    var classpathFile: String? = null

    @Input(required = false)
    var kotlinCompilerClasspathFile: String? = null

    @Input(required = false)
    var kotlinCompilerClasspath: List<String> = emptyList()

    /** Task paths providing compiler JARs. Declare the same tasks as dependencies. */
    @Input(required = false, taskPaths = true)
    var kotlinCompilerJars: List<String> = emptyList()

    @Input(required = false)
    var release: String = "17"

    @Input(required = false)
    var javaHome: String = System.getProperty("java.home")

    @Input(required = false)
    var javaOptions: List<String> = emptyList()

    @Input(required = false)
    var kotlinOptions: List<String> = emptyList()

    protected fun compileSources(
        base: File, classes: File, scope: SourceScope?, requireSources: Boolean, main: JvmSourceTask? = null
    ) {
        val javaSources = javaSources(base, scope)
        val kotlinSources = kotlinSources(base, scope)
        if (javaSources.isEmpty() && kotlinSources.isEmpty()) {
            if (requireSources) throw YABuildException("No Java or Kotlin sources found in ${sourceRoots(scope?.sources.orEmpty())}")
            return
        }
        val moduleName = getModule().getName()?.takeIf { it.isNotBlank() } ?: "main"
        val mainClasspath = main?.let { listOf(it.dir("classes").absoluteFile) + it.libraries(base) }.orEmpty()
        val compileClasspath = (listOf(classes) + libraries(base) + mainClasspath)
            .distinct().joinToString(File.pathSeparator) { it.path }
        if (kotlinSources.isNotEmpty()) {
            val compilerClasspath = compilerLibraries(base).ifEmpty { main?.compilerLibraries(base).orEmpty() }
            if (compilerClasspath.isEmpty()) throw YABuildException("Kotlin sources require a Kotlin compiler classpath")
            runTool(base, "java", listOf("-cp", compilerClasspath.joinToString(File.pathSeparator) { it.path },
                "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", "-Xjdk-release=$release", "-no-stdlib", "-no-reflect",
                "-module-name", moduleName,
                "-classpath", compileClasspath, "-d", classes.path
            ) + kotlinOptions + kotlinSources + javaSources)
        }
        if (javaSources.isNotEmpty()) {
            val options = listOf("--release", release, "-g", "-classpath", compileClasspath) + javaOptions
            JavacTask.compile(base, base.resolve(javaHome), classes, options, javaSources)
        }
    }

    protected fun compilerLibraries(base: File): List<File> =
        getModule().jarProducts(kotlinCompilerJars) + kotlinCompilerClasspath.map { base.resolve(it) } +
            kotlinCompilerClasspathFile?.let { getModule().jarClasspath(it) }.orEmpty()

    internal fun libraries(base: File): List<File> =
        getModule().jarProducts(moduleJars) + classpath.map { base.resolve(it) } +
            classpathFile?.let { getModule().jarClasspath(it) }.orEmpty()

    internal fun javaSources(base: File, scope: SourceScope?): List<String> =
        sourceFiles(base, sourceRoots(scope?.java.orEmpty()), "java")

    protected fun kotlinSources(base: File, scope: SourceScope?): List<String> =
        sourceFiles(base, sourceRoots(scope?.kotlin.orEmpty()), "kt")

    private fun sourceRoots(default: List<String>): List<String> =
        if (this::sources.isInitialized) sources else default

    protected fun ideSourceRoots(default: List<String>): List<String> =
        (otherProperties?.get("sources") as? List<*>)?.filterIsInstance<String>() ?: sourceRoots(default)

    protected fun sourceFiles(base: File, roots: List<String>, extension: String): List<String> =
        roots.asSequence().flatMap { base.resolve(it).walkTopDown() }
            .filter { it.isFile && it.extension == extension }
            .map { it.path }.distinct().sorted().toList()

    protected fun runTool(directory: File, tool: String, arguments: List<String>) =
        runJdkTool(directory, javaHome, tool, arguments)
}

internal fun runJdkTool(directory: File, javaHome: String, tool: String, arguments: List<String>) {
    OsUtils.execCmd(directory, *jdkCommand(directory, javaHome, tool, arguments).toTypedArray())
}

internal fun jdkCommand(directory: File, javaHome: String, tool: String, arguments: List<String>): List<String> {
    val executable = if (File.separatorChar == '\\') "$tool.exe" else tool
    val command = directory.resolve(javaHome).resolve("bin/$executable").path
    return listOf(command) + arguments
}
