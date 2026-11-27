package com.github.kostyasha.yabuild.utils

import com.github.kostyasha.yabuild.api.ChangeStatus
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.TaskParent
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.io.filter.IncludeDir
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.io.File
import java.io.IOException
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.util.ArrayList
import java.util.Arrays
import java.util.Collections
import java.util.Comparator
import java.util.HashMap
import java.util.HashSet
import java.util.Objects
import java.util.function.Consumer
import java.util.function.Function
import java.util.stream.Collectors
import org.apache.commons.io.FileUtils
import org.apache.tools.ant.types.selectors.SelectorUtils

object ProductUtils {
    @JvmOverloads
    @JvmStatic
    fun compareProducts(
        current: MutableList<Product>,
        previous: MutableList<Product>?,
        explain: Consumer<String>? = null
    ): ChangeStatus = compareProducts(current, previous, explain) { checkNotNull(it.dst) }

    fun compareProducts(
        current: MutableList<Product>,
        previous: MutableList<Product>?,
        explain: Consumer<String>?,
        describe: (Product) -> String
    ): ChangeStatus {
        if (previous == null) return ChangeStatus.NEW

        val newMap = byDestination(current)
        val oldMap = byDestination(previous)
        var status = ChangeStatus.UPTODATE

        for (entry in newMap.entries) {
            val destination = entry.key
            val newProducts = entry.value
            val oldProducts = oldMap.remove(destination)
            verifyMetaCollision(newProducts)
            if (oldProducts == null) {
                status = ChangeStatus.CHANGED
                if (explain != null) explain.accept("added '${describe(newProducts.first())}'")
                continue
            }

            verifyMetaCollision(oldProducts)
            val product = newProducts.iterator().next()
            val old = oldProducts.iterator().next()
            if (product.isChanged(old)) {
                status = ChangeStatus.CHANGED
                if (explain != null) {
                    val label = describe(product)
                    if (product.digest == null || old.digest == null) {
                        explain.accept("missing fingerprint for '$label'")
                    } else if (!product.digest.contentEquals(old.digest)) {
                        explain.accept("contents changed for '$label'")
                    }
                    if (product.getMeta() != old.getMeta()) {
                        explain.accept("metadata changed for '$label'")
                    }
                }
            }
        }

        for (removed in oldMap.values) {
            status = ChangeStatus.CHANGED
            if (explain != null) explain.accept("removed '${describe(removed.first())}'")
        }
        return status
    }

    private fun byDestination(products: MutableList<Product>): MutableMap<String, HashSet<Product>> {
        val result = linkedMapOf<String, HashSet<Product>>()
        for (product in products) {
            result.computeIfAbsent(product.dst!!) { key: String? -> HashSet<Product>() }.add(product)
        }
        return result
    }

    @JvmStatic
    fun verifyMetaCollision(vararg products: Product?) {
        val p = HashSet<Product>(java.util.List.of<Product>(*products))
        verifyMetaCollision(p)
    }

    @JvmStatic
    fun verifyMetaCollision(products: HashSet<Product>) {
        val metas = HashSet<Any?>()
        products.forEach(Consumer { p: Product? -> metas.add(p!!.getMeta()) })
        check(metas.size <= 1) { "Meta collision " + metas }
    }

    /**
     * Flattens product inputs into a list of products.
     */
    @Throws(YABuildException::class)
    @JvmStatic
    fun expand(vararg objects: Any?): MutableList<Product> {
        val out: MutableList<Product> = ArrayList()
        Arrays.stream<Any?>(objects)
            .forEach { obj: Any? ->
                if (obj == null) {
                    // do nothing
                } else if (obj is Product) {
                    out.add(obj)
                } else if (obj is MutableCollection<*>) {
                    obj.stream()
                        .filter { obj: Any? -> Objects.nonNull(obj) }
                        .forEach { lprobj: Any? ->
                            if (lprobj is Product) {
                                out.add(lprobj)
                            } else {
                                out.addAll(expand(lprobj))
                            }
                        }
                } else if (obj is ProductsProvider) {
                    out.addAll(obj.get())
                } else if (obj is TaskInstance) {
                    out.addAll(expand(obj.task.output))
                } else if (obj is String) {
                    val file = File(obj)
                    if (file.isDirectory()) {
                        try {
                            Files.walk(file.toPath()).use { paths ->
                                paths.filter { path: Path? -> !path!!.toFile().isDirectory() }
                                    .forEach { path: Path? ->
                                        out.add(
                                            Product.newProduct(
                                                path!!.toFile(),
                                                PathUtils.relativeToParent(file, path.toFile())
                                            )
                                        )
                                    }
                            }
                        } catch (io: IOException) {
                            throw YABuildException(io)
                        }
                    } else {
                        out.add(Product.newProduct(file))
                    }
                } else {
                    throw YABuildException("Can't expand class " + obj.javaClass)
                }
            }
        return out
    }

    @Throws(YABuildException::class)
    @JvmStatic
    fun expandParallel(vararg objects: Any?): MutableList<Product> {
//        final List<Product> out = new ArrayList<>();
        val out = Collections.synchronizedList<Product>(ArrayList<Product>())
        Arrays.stream<Any?>(objects)
            .parallel()
            .forEach { obj: Any? ->
                if (obj == null) {
                    // do nothing
                } else if (obj is Product) {
                    out.add(obj)
                } else if (obj is MutableCollection<*>) {
                    obj.stream()
                        .parallel()
                        .filter { obj: Any? -> Objects.nonNull(obj) }
                        .forEach { lprobj: Any? ->
                            if (lprobj is Product) {
                                out.add(lprobj)
                            } else {
                                out.addAll(expand(lprobj))
                            }
                        }
                } else if (obj is ProductsProvider) {
                    out.addAll(obj.get())
                } else if (obj is TaskInstance) {
                    out.addAll(expand(obj.task.output))
                } else if (obj is String) {
                    val file = File(obj)
                    if (file.isDirectory()) {
                        try {
                            Files.walk(file.toPath()).use { paths ->
                                val collect = paths.parallel()
                                    .filter { path: Path? -> !path!!.toFile().isDirectory() }
                                    .map<Product> { path: Path? ->
                                        Product.newProduct(
                                            path!!.toFile(),
                                            PathUtils.relativeToParent(file, path.toFile())
                                        )
                                    }
                                    .collect(Collectors.toSet())
                                out.addAll(collect)
                            }
                        } catch (io: IOException) {
                            throw YABuildException(io)
                        }
                    } else {
                        out.add(Product.newProduct(file))
                    }
                } else {
                    throw YABuildException("Can't expand class " + obj.javaClass)
                }
            }
        return out
    }

    @Throws(YABuildException::class)
    @JvmStatic
    fun copySmart(
        srcProducts: MutableList<Product>, dstDir: File,
        logContext: TaskParent, mdebug: Boolean
    ): MutableList<Product> {
        dstDir.mkdirs()
        val dstProducts = expandDir(dstDir)

        // Delete dst which doesn't exist.
        val dsts = srcProducts.stream().map<String> { obj: Product? -> obj!!.dst }.toList()
        for (dstp in dstProducts) {
            if (!dsts.contains(dstp.dst)) {
                val file = File(dstDir, dstp.dst)
                // TODO relativize
                logContext.logln("Removing ", file.getAbsolutePath())
                FileUtils.deleteQuietly(file)
            }
        }
        // Cleanup dirs
        for (emptyDir in getEmptyDirs(dstDir)) {
            logContext.logln("Removing empty dir: ", emptyDir.getAbsolutePath())
            emptyDir.delete()
        }

        // Copy new files
        val outProducts: MutableList<Product> = ArrayList()
        val dstsMap = dstProducts.stream()
            .collect(Collectors.toMap(Function { obj: Product? -> obj!!.dst }, Function { c: Product? -> c }))

        for (srcp in srcProducts) {
            // creating dst product with meta copy from source
            val dstp: Product = Product.newProduct(File(dstDir, srcp.dst), srcp.dst, srcp.getMeta())
            dstp.setMTime(srcp.getMTime())
            dstp.setDigest(srcp.digest)

            //TODO faster verification
            if (srcp.dirty == true) {
                dstp.setDirty()
            }
            // 1. if there is no dst, then copy
            // 2. check src vs dst for change
            if (!dstsMap.containsKey(dstp.dst) || dstp.isChangedRefreshed) {
                dstp.setDirty()
                if (mdebug && dstsMap.containsKey(srcp.dst)) {
                    logContext.logln("[MDEBUG] dstp.dst ", rootPath(dstsMap.get(srcp.dst)!!.dst))
                    logContext.logln("[MDEBUG] dstp.meta ", dstp.getMeta())
                    logContext.logln("[MDEBUG] srcp.dst ", rootPath(srcp.dst))
                    logContext.logln("[MDEBUG] src.meta ", srcp.getMeta())
                }

                dstp.srcFile.getParentFile().mkdirs()
                if (mdebug) {
                    logContext.logln(
                        "Copying ", rootPath(srcp.srcFile.getAbsolutePath()),
                        " to ", rootPath(dstp.src)
                    )
                }
                dstp.copySrcFileFrom(srcp)
                // Always update mtime and digest
                // Either it will keep mtime/digest before copy.
                dstp.fingerprint(true)
            }
            outProducts.add(dstp)
        }
        return outProducts
    }

    /**
     * Todo relativize from module.
     */
    private fun rootPath(dst: String?): String? {
        return dst
    }

    @Throws(YABuildException::class)
    private fun getEmptyDirs(dstDir: File): MutableList<File> {
        if (!dstDir.exists()) {
            return mutableListOf<File>()
        }
        try {
            Files.walk(dstDir.toPath()).use { paths ->
                return paths.sorted(Comparator.reverseOrder<Path>())
                    .map<File> { obj: Path? -> obj!!.toFile() }
                    .filter { obj: File? -> obj!!.isDirectory() }  //                    .filter(dir -> !dir.equals(dstDir))
                    .filter { dir: File? -> dir!!.listFiles().size == 0 }
                    .toList()
            }
        } catch (e: IOException) {
            throw YABuildException(e)
        }
    }

    @Throws(YABuildException::class)
    @JvmStatic
    fun expandDir(dir: File?): MutableList<Product> {
        val out = ArrayList<Product>()
        // everything under 'dir'
        val includeDir = IncludeDir("")
        try {
            includeDir.apply(out, dir)
        } catch (e: IOException) {
            throw YABuildException(e)
        }
        return out
    }

    @Throws(YABuildException::class)
    @JvmStatic
    fun filter(productsProvider: ProductsProvider, filterDstPattern: String): MutableList<Product> {
        return productsProvider.get()
            .stream()
            .filter { pr: Product? -> SelectorUtils.matchPath(filterDstPattern, pr!!.dst) }
            .toList()
    }

    @Throws(YABuildException::class)
    @JvmStatic
    fun filterGlob(productsProvider: ProductsProvider, glob: String?): MutableList<Product> {
        val pathMatcher = FileSystems.getDefault().getPathMatcher("glob:" + glob)
        return productsProvider.get()
            .stream()
            .filter { pr: Product? -> pathMatcher.matches(Path.of(pr!!.dst)) }
            .toList()
    }

    @JvmStatic
    fun verifyListContainsProducts(list: MutableList<*>) {
        for (o in list) {
            if (o !is Product) {
                throw RuntimeException("Not a product: " + o!!.javaClass)
            }
        }
    }
}
