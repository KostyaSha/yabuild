package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.io.filter.Filter
import com.github.kostyasha.yabuild.exceptions.YABuildException

open class IncrementalProductsProviderToProductsProvider : FieldTransform<ProductsProvider> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is IncrementalProductsProvider && ProductsProvider::class.java == to
    }

    @Throws(YABuildException::class)
    override fun transform(task: AbstractTask, obj: Any): ProductsProvider {
        val pp = obj as IncrementalProductsProvider

        return ProductsProvider(pp.taskParent, pp.get(), mutableListOf<Filter>())
    }
}
