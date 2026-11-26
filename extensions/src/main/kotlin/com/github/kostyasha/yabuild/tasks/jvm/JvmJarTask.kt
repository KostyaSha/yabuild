package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.tasks.java.JarTask
import com.github.kostyasha.yabuild.tasks.java.JavacTask
import com.github.kostyasha.yabuild.utils.OsUtils
import java.io.File
import java.io.IOException
import java.util.jar.Attributes
import java.util.jar.JarFile
import java.util.jar.Manifest

/** Compiles JVM sources and packages the classes and resources. All paths are relative to the module. */
@Task(JvmJarSpec::class)
class JvmJarTask : AbstractTask() {
    @Input
    lateinit var sources: List<String>

    /** Directories whose contents are copied into the archive root. */
    @Input(required = false)
    var resources: List<String> = emptyList()

    @Input(required = false)
    var jarName: String? = null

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

    @Output
    lateinit var jar: Product

    override val isAlwaysRun: Boolean get() = true

    override fun doBuild() {
        try {
            buildJar()
        } catch (e: IOException) {
            throw YABuildException(e)
        }
    }

    private fun buildJar() {
        val module = getModule()
        val moduleName = module.getName()?.takeIf { it.isNotBlank() } ?: "main"
        val base = module.dir("").absoluteFile
        val classes = dir("classes").absoluteFile.apply { mkdirs() }
        val libraries = listOf(classes) + module.jarProducts(moduleJars) +
            classpath.map { base.resolve(it) } +
            classpathFile?.let { module.jarClasspath(it) }.orEmpty()
        val compileClasspath = libraries.joinToString(File.pathSeparator) { it.path }
        val sourceFiles = sources.asSequence().flatMap { base.resolve(it).walkTopDown() }
            .filter { it.isFile }.distinct().sortedBy { it.path }.groupBy { it.extension }
        val javaSources = sourceFiles["java"].orEmpty().map { it.path }
        val kotlinSources = sourceFiles["kt"].orEmpty().map { it.path }
        if (javaSources.isEmpty() && kotlinSources.isEmpty()) {
            throw YABuildException("No Java or Kotlin sources found in $sources")
        }
        if (kotlinSources.isNotEmpty()) {
            val compilerClasspath = kotlinCompilerClasspath.map { base.resolve(it) } +
                kotlinCompilerClasspathFile?.let { module.jarClasspath(it) }.orEmpty()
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

        resources.map { base.resolve(it) }.filter { it.isDirectory }
            .forEach { it.copyRecursively(classes, overwrite = true) }
        val output = file(jarName ?: "$moduleName.jar").absoluteFile
        output.parentFile.mkdirs()
        val manifest = classes.resolve(JarFile.MANIFEST_NAME)
        if (!manifest.isFile) {
            manifest.parentFile.mkdirs()
            val defaultManifest = Manifest()
            defaultManifest.mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
            manifest.outputStream().use(defaultManifest::write)
        }
        val entries = classes.walkTopDown().filter { it.isFile && it != manifest }
            .sortedBy { it.path }.map { Product.newProduct(it, it.relativeTo(classes).invariantSeparatorsPath) }
        JarTask.writeJar(listOf(Product.newProduct(manifest, JarFile.MANIFEST_NAME)) + entries.toList(), output)
        jar = Product.newProduct(output).fingerprint()
    }

    private fun runTool(directory: File, tool: String, arguments: List<String>) {
        val executable = if (File.separatorChar == '\\') "$tool.exe" else tool
        val command = directory.resolve(javaHome).resolve("bin/$executable").path
        OsUtils.execCmd(directory, *(listOf(command) + arguments).toTypedArray())
    }
}
