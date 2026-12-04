package com.github.kostyasha.yabuild.api.io

import com.github.kostyasha.yabuild.api.TaskParent
import com.github.kostyasha.yabuild.api.io.filter.Filter
import com.github.kostyasha.yabuild.api.io.filter.IncludeDir
import java.util.LinkedList

/** Collects file inputs from directories relative to the supplied task or module. */
open class ProductsBuilder(@Transient private val module: TaskParent) {
    @Transient
    var actions: MutableList<Filter> = LinkedList()

    /** Includes the files under a directory and preserves their relative destinations. */
    open fun includeDir(includeDir: String): ProductsBuilder {
        actions.add(IncludeDir(includeDir))
        return this
    }

    /** Provides the current products and access to changes from the preceding successful build. */
    open fun incremental(): IncrementalProductsProvider {
        return IncrementalProductsProvider(module, mutableListOf<Product>(), actions)
    }

    /** Provides the current products with fingerprints for task input comparison. */
    open val productsProvider: ProductsProvider
        get() = ProductsProvider(module, mutableListOf<Product>(), actions)

    companion object {
        @JvmStatic
        fun newProductsBuilder(context: TaskParent): ProductsBuilder {
            return ProductsBuilder(context)
        }
    }
}
