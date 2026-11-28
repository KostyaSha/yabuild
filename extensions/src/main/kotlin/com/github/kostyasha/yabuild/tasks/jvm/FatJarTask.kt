package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.io.File
import java.io.IOException
import java.util.jar.Attributes
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarOutputStream
import java.util.jar.Manifest

/** Merges JAR contents, including service and YABuild extension descriptors. */
@Task(FatJarSpec::class)
class FatJarTask : AbstractTask() {
    @Input
    lateinit var jarName: String

    @Input(required = false)
    var mainClass: String? = null

    @Input(required = false, taskPaths = true)
    var moduleJars: List<String> = emptyList()

    @Input(required = false)
    var archives: List<String> = emptyList()

    @Input(required = false)
    var manifestAttributes: Map<String, String> = emptyMap()

    @Input(required = false)
    var classpathFile: String? = null

    @Output
    lateinit var jar: Product

    override val isAlwaysRun: Boolean get() = true

    override fun doBuild() {
        val module = getModule()
        val base = module.dir("").absoluteFile
        val inputs = module.jarProducts(moduleJars) + archives.map { base.resolve(it) } +
            classpathFile?.let { module.jarClasspath(it) }.orEmpty()
        if (inputs.isEmpty()) throw YABuildException("At least one input JAR is required")
        val target = file(jarName)
        try {
            target.parentFile.mkdirs()
            assemble(target, inputs)
            jar = Product.newProduct(target).fingerprint()
        } catch (e: IOException) {
            throw YABuildException(e)
        }
    }

    private fun assemble(target: File, inputs: List<File>) {
        val manifest = Manifest().apply {
            mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
            mainClass?.let { mainAttributes[Attributes.Name.MAIN_CLASS] = it }
            mainAttributes.putValue("Multi-Release", "true")
            manifestAttributes.forEach(mainAttributes::putValue)
        }
        val written = hashSetOf<String>()
        val services = linkedMapOf<String, MutableSet<String>>()
        JarOutputStream(target.outputStream(), manifest).use { output ->
            for (file in inputs) {
                try {
                    JarFile(file).use { input ->
                        for (entry in input.entries()) {
                            val name = entry.name
                            if (entry.isDirectory || skip(name)) continue
                            if (name.startsWith("META-INF/services/") || name.startsWith("META-INF/yabuild/")) {
                                val providers = services.getOrPut(name) { linkedSetOf() }
                                input.getInputStream(entry).bufferedReader().useLines { lines ->
                                    lines.map { it.trim() }.filter { it.isNotEmpty() }.forEach(providers::add)
                                }
                            } else if (written.add(name)) {
                                output.putNextEntry(JarEntry(name))
                                input.getInputStream(entry).use { it.copyTo(output) }
                                output.closeEntry()
                            }
                        }
                    }
                } catch (e: IOException) {
                    throw IOException("Cannot merge $file", e)
                }
            }
            for ((name, providers) in services) {
                output.putNextEntry(JarEntry(name))
                output.write(providers.joinToString("\n", postfix = "\n").toByteArray())
                output.closeEntry()
            }
        }
    }

    private fun skip(name: String): Boolean =
        name == JarFile.MANIFEST_NAME || name == "META-INF/INDEX.LIST" || name == "module-info.class" ||
            versionedModule.matches(name) || signature.matches(name)

    private companion object {
        val versionedModule = Regex("META-INF/versions/[^/]+/module-info\\.class")
        val signature = Regex("META-INF/[^/]+\\.(SF|RSA|DSA|EC)", RegexOption.IGNORE_CASE)
    }
}
