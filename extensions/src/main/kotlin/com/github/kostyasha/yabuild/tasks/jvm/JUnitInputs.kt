package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import java.io.File
import java.io.IOException

internal class JUnitInputs(
    @Transient private val owner: AbstractTask,
    @Transient private val roots: () -> Map<String, List<File>>
) : ProductsProvider(owner, mutableListOf()) {
    override fun build(): ProductsProvider {
        val fingerprints = HashMap<File, Product>()
        val module = owner.getModule()
        products = buildList {
            for ((kind, paths) in roots()) {
                paths.forEachIndexed { index, root ->
                    root.walkTopDown().filter(File::isFile).forEach { file ->
                        val path = file.absoluteFile.normalize()
                        val fingerprint = fingerprints.getOrPut(path) { fingerprintInput(Product.newProduct(path)) }
                        add(Product.newProduct(path, "$kind[$index]/${module.jarInputPath(path)}")
                            .copyFingerprintFrom(fingerprint))
                    }
                }
            }
        }.toMutableList()
        return this
    }

    private fun writeReplace(): Any = ProductsProvider(owner, products)
}

internal fun junitJavaInputs(base: File, javaHome: String): List<File> =
    listOf(File(jdkCommand(base, javaHome, "java", emptyList()).single()), base.resolve(javaHome).resolve("release"))

internal fun File.recreateJvmOutput() {
    if (!deleteRecursively() || !mkdirs()) throw IOException("Cannot recreate $this")
}
