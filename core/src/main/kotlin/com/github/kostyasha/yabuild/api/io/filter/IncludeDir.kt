package com.github.kostyasha.yabuild.api.io.filter

import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.utils.PathUtils
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

class IncludeDir : IncludeFilter {
    private val dir: String
    private var subDir: String? = null

    /**
     * Directory files from will be included.
     * Product will have relative to this dir dst.
     */
    constructor(dir: String) {
        this.dir = dir
    }

    /**
     * <pre>
     * `Product.expand('res/ui' => "** / *.png")      =      Product[src='res/ui/dialog/button_ok.png', dst='dialog/button_ok.png']  `
    </pre> *
     *
     *
     * ("subDir", "dir")
     * Product[src="subDir/dir/file.png", dst="file.png")
     *
     * @param subDir directory from which include files
     * @param dir    directory under which generate Product dst name.
     */
    constructor(subDir: String?, dir: String) {
        this.subDir = subDir
        this.dir = dir
    }

    @Throws(IOException::class)
    override fun apply(products: MutableList<Product>, baseDir: File?) {
        val rootDir = File(baseDir, dir)
        Files.walk(rootDir.toPath()).use { paths ->
            paths.filter { path: Path? -> !path!!.toFile().isDirectory() }
                .forEach { path: Path? ->
                    products.add(
                        Product.newProduct(
                            path!!.toFile(),
                            PathUtils.relativeToParent(rootDir, path.toFile())
                        )
                    )
                }
        }
    }
}
