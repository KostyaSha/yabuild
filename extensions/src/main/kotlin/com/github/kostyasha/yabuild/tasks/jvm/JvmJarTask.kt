package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.tasks.java.JarTask
import java.io.File
import java.io.IOException
import java.util.jar.Attributes
import java.util.jar.JarFile
import java.util.jar.Manifest

/** Compiles JVM sources and packages the classes and resources. All paths are relative to the module. */
@Task(JvmJarSpec::class)
class JvmJarTask : JvmSourceTask() {
    /** Directories whose contents are copied into the archive root. */
    @Input(required = false)
    var resources: List<String>? = null

    @Input(required = false)
    var jarName: String? = null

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
        val scope = sourceScope?.let(module::sourceScope)
        compileSources(base, classes, scope, requireSources = true)

        (resources ?: scope?.resources.orEmpty()).map { base.resolve(it) }.filter { it.isDirectory }
            .forEach { it.copyRecursively(classes, overwrite = true) }
        val output = file(jarName ?: "$moduleName.jar").absoluteFile
        val entries = classes.walkTopDown().filter { it.isFile }.sortedBy { it.path }
            .map { Product.newProduct(it, it.relativeTo(classes).invariantSeparatorsPath) }.toList()
        jar = writeJvmJar(entries, output, file("default-manifest.mf"))
    }
}

internal fun writeJvmJar(entries: List<Product>, output: File, defaultManifestFile: File): Product {
    output.parentFile.mkdirs()
    val manifest = entries.firstOrNull { it.dst == JarFile.MANIFEST_NAME } ?: run {
        val contents = Manifest()
        contents.mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
        defaultManifestFile.outputStream().use(contents::write)
        Product.newProduct(defaultManifestFile, JarFile.MANIFEST_NAME)
    }
    JarTask.writeJar(listOf(manifest) + entries.filter { it.dst != JarFile.MANIFEST_NAME }, output)
    return Product.newProduct(output).fingerprint()
}
