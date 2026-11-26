package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.io.filter.Filter
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.utils.ProductUtils

/**
 * todo: maybe replace with CollectionToProductsProviderTransform
 */
open class ListToProductsProviderTransform : FieldTransform<ProductsProvider> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is MutableList<*> && ProductsProvider::class.java.isAssignableFrom(to)
    }

    @Throws(YABuildException::class)
    override fun transform(task: AbstractTask, obj: Any): ProductsProvider {
        val productsList = ProductUtils.expand(obj)

        return ProductsProvider(task.getModule(), productsList, mutableListOf<Filter>())
    }
}
