package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider
import com.github.kostyasha.yabuild.api.io.ProductsBuilder
import com.github.kostyasha.yabuild.exceptions.YABuildException

open class ProductBuilderToIncrementalProductsProvider : FieldTransform<IncrementalProductsProvider> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is ProductsBuilder && IncrementalProductsProvider::class.java == to
    }

    @Throws(YABuildException::class)
    override fun transform(task: AbstractTask, obj: Any): IncrementalProductsProvider? {
        val productsBuilder = obj as ProductsBuilder
        return productsBuilder.incremental()
    }
}
