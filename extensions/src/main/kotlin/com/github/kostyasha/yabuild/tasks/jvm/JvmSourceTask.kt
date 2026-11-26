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

    /** Task paths that produce JARs. Declare the same tasks as dependencies. */
    @Input(required = false)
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

    @Input(required = false)
    var release: String = "17"

    @Input(required = false)
    var javaHome: String = System.getProperty("java.home")

    @Input(required = false)
    var javaOptions: List<String> = emptyList()

    @Input(required = false)
    var kotlinOptions: List<String> = emptyList()

    protected fun compileSources(base: File, classes: File, scope: SourceScope?, requireSources: Boolean) {
        val moduleName = getModule().getName()?.takeIf { it.isNotBlank() } ?: "main"
        val libraries = listOf(classes) + libraries(base)
        val compileClasspath = libraries.joinToString(File.pathSeparator) { it.path }
        val javaSources = javaSources(base, scope)
        val kotlinSources = sourceFiles(base, sourceRoots(scope?.kotlin.orEmpty()), "kt")
        if (requireSources && javaSources.isEmpty() && kotlinSources.isEmpty()) {
            throw YABuildException("No Java or Kotlin sources found in ${sourceRoots(scope?.sources.orEmpty())}")
        }
        if (kotlinSources.isNotEmpty()) {
            val compilerClasspath = kotlinCompilerClasspath.map { base.resolve(it) } +
                kotlinCompilerClasspathFile?.let { getModule().jarClasspath(it) }.orEmpty()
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

    internal fun libraries(base: File): List<File> =
        getModule().jarProducts(moduleJars) + classpath.map { base.resolve(it) } +
            classpathFile?.let { getModule().jarClasspath(it) }.orEmpty()

    internal fun javaSources(base: File, scope: SourceScope?): List<String> =
        sourceFiles(base, sourceRoots(scope?.java.orEmpty()), "java")

    private fun sourceRoots(default: List<String>): List<String> =
        if (this::sources.isInitialized) sources else default

    protected fun sourceFiles(base: File, roots: List<String>, extension: String): List<String> =
        roots.asSequence().flatMap { base.resolve(it).walkTopDown() }
            .filter { it.isFile && it.extension == extension }
            .map { it.path }.distinct().sorted().toList()

    protected fun runTool(directory: File, tool: String, arguments: List<String>) =
        runJdkTool(directory, javaHome, tool, arguments)
}

internal fun runJdkTool(directory: File, javaHome: String, tool: String, arguments: List<String>) {
    val executable = if (File.separatorChar == '\\') "$tool.exe" else tool
    val command = directory.resolve(javaHome).resolve("bin/$executable").path
    OsUtils.execCmd(directory, *(listOf(command) + arguments).toTypedArray())
}
