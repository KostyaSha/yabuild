package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.exceptions.YABuildException

open class ProductsProviderToIncrementalProductsProvider : FieldTransform<IncrementalProductsProvider> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is ProductsProvider && IncrementalProductsProvider::class.java == to
    }

    override fun transform(task: AbstractTask, obj: Any): IncrementalProductsProvider {
        val pp = obj as ProductsProvider

        try {
            return IncrementalProductsProvider(pp.taskParent, pp.get())
        } catch (e: YABuildException) {
            throw RuntimeException(e)
        }
    }
}
