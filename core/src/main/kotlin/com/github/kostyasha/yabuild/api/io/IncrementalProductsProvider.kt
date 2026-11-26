package com.github.kostyasha.yabuild.api.io

import com.github.kostyasha.yabuild.api.TaskParent
import com.github.kostyasha.yabuild.api.io.filter.Filter
import com.github.kostyasha.yabuild.api.module.Module
import java.io.Serial
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * Provides current input and previous.
 * TODO refactor and add new/added/changed/deleted lists.
 */
open class IncrementalProductsProvider : ProductsProvider {
    @Transient
    var oldProvider: ProductsProvider? = null

    open fun setOldProductsProvider(oldProvider: ProductsProvider?) {
        this.oldProvider = oldProvider
    }

    constructor(module: TaskParent, products: MutableList<Product>) : super(
        module,
        products,
        mutableListOf<Filter>()
    )

    constructor(module: TaskParent, products: MutableList<Product>, actions: MutableList<Filter>?) : super(
        module,
        products,
        mutableListOf<Filter>()
    )

    constructor(module: Module) : super(module)

    override fun toString(): String {
        val sb = StringBuilder("IncrementalProductsProvider{")
        sb.append("products=").append(products)
        sb.append('}')
        return sb.toString()
    }

    companion object {
        @JvmField
        val log: Logger? = LoggerFactory.getLogger(IncrementalProductsProvider::class.java)

        @Serial
        private const val serialVersionUID = 1L
    }
}
