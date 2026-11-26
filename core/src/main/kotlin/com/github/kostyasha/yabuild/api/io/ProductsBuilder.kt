package com.github.kostyasha.yabuild.api.io

import com.github.kostyasha.yabuild.api.TaskParent
import com.github.kostyasha.yabuild.api.io.filter.Filter
import com.github.kostyasha.yabuild.api.io.filter.IncludeDir
import java.util.LinkedList

open class ProductsBuilder(module: TaskParent) {
    @Transient
    private val module: TaskParent

    @Transient
    var actions: MutableList<Filter> = LinkedList()

    init {
        this.module = module
    }

    //    /**
    //     * Sets path under module context.
    //     */
    //    public ProductsBuilder from(String baseDir) {
    //        this.baseDir = baseDir;
    //        return this;
    //    }
    /**
     * Marks what should be included from the basedir.
     */
    open fun includeDir(includeDir: String): ProductsBuilder {
        actions.add(IncludeDir(includeDir))
        return this
    }

    //    public ProductsBuilder from(String subDir, String includeDir) {
    //        actions.add(new IncludeDir(module.dir(subDir), includeDir));
    //        return this;
    //    }
    open fun incremental(): IncrementalProductsProvider {
        return IncrementalProductsProvider(module, mutableListOf<Product>(), actions)
    }

    open val productsProvider: ProductsProvider
        //    public ProductsProvider nonIncremental() {
        get() = ProductsProvider(module, mutableListOf<Product>(), actions)

    companion object {
        @JvmStatic
        fun newProductsBuilder(context: TaskParent): ProductsBuilder {
            return ProductsBuilder(context)
        }
    }
}
