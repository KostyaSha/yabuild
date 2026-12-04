package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.IdeApplicationTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.api.TaskPath
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.module.SourceScope
import com.github.kostyasha.yabuild.api.module.SourceScopeKind
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.tasks.java.JarTask
import java.io.File
import java.io.IOException
import java.net.URI
import java.nio.file.Path
import java.util.jar.Attributes
import java.util.jar.JarFile
import java.util.jar.Manifest

/** Compiles JVM sources and packages the classes and resources. All paths are relative to the module. */
@Task(JvmJarSpec::class)
class JvmJarTask : JvmSourceTask(), IdeApplicationTask {
    /** Directories whose contents are copied into the archive root. */
    @Input(required = false)
    var resources: List<String>? = null

    @Input(required = false)
    var jarName: String? = null

    @Input(required = false)
    var manifestClasspath: List<String> = emptyList()

    @Output
    lateinit var jar: Product

    @Input
    private val jarInputs = JarInputs(this)

    override fun ideApplicationSourceRoots(): List<Path> {
        val module = getModule()
        val scopeName = otherProperties?.get("sourceScope") as? String ?: sourceScope
        val scope = scopeName?.let(module::sourceScope)
        if (scope?.kind == SourceScopeKind.TEST) return emptyList()
        val base = module.dir("")
        return ideSourceRoots(scope?.sources.orEmpty()).map { base.resolve(it).toPath() }
    }

    override fun ideApplicationClasspathTasks(): List<String> {
        val references = (otherProperties?.get("moduleJars") as? List<*>)?.filterIsInstance<String>() ?: moduleJars
        return references.map { TaskPath.parse(getModule(), it).fullPath }
    }

    override fun ideApplicationLibraries(): List<Path> = libraries(getModule().dir("").absoluteFile).map(File::toPath)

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
        val classes = dir("classes").absoluteFile
        if (!classes.deleteRecursively() || !classes.mkdirs()) throw IOException("Could not recreate $classes")
        val scope = sourceScope?.let(module::sourceScope)
        compileSources(base, classes, scope, requireSources = true)

        resourceDirectories(base, scope).forEach { it.copyRecursively(classes, overwrite = true) }
        val output = file(jarName ?: "$moduleName.jar").absoluteFile
        val entries = classes.walkTopDown().filter { it.isFile }.sortedBy { it.path }
            .map { Product.newProduct(it, it.relativeTo(classes).invariantSeparatorsPath) }.toList()
        jar = writeJvmJar(entries, output, file("default-manifest.mf"), manifestClasspath)
    }

    private fun resourceDirectories(base: File, scope: SourceScope?): List<File> =
        (resources ?: scope?.resources.orEmpty()).map(base::resolve).filter(File::isDirectory)

    // The executor builds providers after the dependency tasks have published their outputs.
    private class JarInputs(@Transient private val owner: JvmJarTask) : ProductsProvider(owner, mutableListOf()) {
        override fun build(): ProductsProvider {
            val module = owner.getModule()
            val base = module.dir("").absoluteFile
            val scope = owner.sourceScope?.let(module::sourceScope)
            val kotlin = owner.kotlinSources(base, scope)
            val fingerprints = HashMap<File, Product>()

            products = buildList {
                fun record(kind: String, file: File) {
                    val path = file.absoluteFile.normalize()
                    val fingerprint = fingerprints.getOrPut(path) { fingerprintInput(Product.newProduct(path)) }
                    add(Product.newProduct(path, "$kind/${module.jarInputPath(path)}")
                        .copyFingerprintFrom(fingerprint))
                }

                fun recordPaths(kind: String, paths: List<File>) {
                    // Directory overlays and classpath lookup use the configured order.
                    paths.forEachIndexed { index, path ->
                        path.walkTopDown().filter(File::isFile).forEach { record("$kind[$index]", it) }
                    }
                }

                owner.javaSources(base, scope).forEach { record("java", File(it)) }
                kotlin.forEach { record("kotlin", File(it)) }
                recordPaths("resources", owner.resourceDirectories(base, scope))
                recordPaths("classpath", owner.libraries(base))
                if (kotlin.isNotEmpty()) recordPaths("kotlinCompilerClasspath", owner.compilerLibraries(base))
            }.toMutableList()
            return this
        }

        override fun describeProduct(product: Product): String {
            if (product.dst?.startsWith("resources[") == true) {
                val path = File(checkNotNull(product.src))
                val moduleRoot = owner.getModule().dir("").absoluteFile
                return (path.relativeToOrNull(moduleRoot) ?: path).invariantSeparatorsPath
            }
            return super.describeProduct(product)
        }

        // Keep task-specific provider classes out of the persisted input snapshot.
        private fun writeReplace(): Any = ProductsProvider(owner, products)

        companion object {
            private const val serialVersionUID = 1L
        }
    }
}

internal fun writeJvmJar(
    entries: List<Product>, output: File, defaultManifestFile: File, manifestClasspath: List<String> = emptyList()
): Product {
    output.parentFile.mkdirs()
    val existing = entries.firstOrNull { it.dst == JarFile.MANIFEST_NAME }
    val manifest = if (existing != null && manifestClasspath.isEmpty()) existing else {
        val contents = existing?.srcFile?.inputStream()?.use(::Manifest) ?: Manifest()
        val attributes = contents.mainAttributes
        attributes.putIfAbsent(Attributes.Name.MANIFEST_VERSION, "1.0")
        if (manifestClasspath.isNotEmpty()) {
            val paths = manifestClasspath.map { path ->
                require(path.isNotBlank() && !path.startsWith('/') && ':' !in path && '\\' !in path) {
                    "Manifest classpath entry must be a relative path with '/' separators: '$path'"
                }
                URI(null, null, path, null).toASCIIString()
            }
            val prior = attributes.getValue(Attributes.Name.CLASS_PATH).orEmpty().split(Regex("\\s+")).filter(String::isNotEmpty)
            attributes[Attributes.Name.CLASS_PATH] = (prior + paths).distinct().joinToString(" ")
        }
        defaultManifestFile.outputStream().use(contents::write)
        Product.newProduct(defaultManifestFile, JarFile.MANIFEST_NAME)
    }
    JarTask.writeJar(listOf(manifest) + entries.filter { it.dst != JarFile.MANIFEST_NAME }, output)
    return Product.newProduct(output).fingerprint()
}
