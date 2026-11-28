package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.ProductsBuilder
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.exceptions.YABuildException

open class ProductsBuilderToProductsProvider : FieldTransform<ProductsProvider> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is ProductsBuilder && ProductsProvider::class.java == to
    }

    @Throws(YABuildException::class)
    override fun transform(task: AbstractTask, obj: Any): ProductsProvider? {
        val productsBuilder = obj as ProductsBuilder
        return productsBuilder.productsProvider.materializeProducts()
    }
}
