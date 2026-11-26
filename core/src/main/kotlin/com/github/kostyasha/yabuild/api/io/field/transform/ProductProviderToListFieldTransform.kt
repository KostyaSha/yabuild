package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.exceptions.ProductsProviderException
import com.github.kostyasha.yabuild.exceptions.YABuildException

open class ProductProviderToListFieldTransform : FieldTransform<MutableList<*>> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is ProductsProvider
                && MutableList::class.java.isAssignableFrom(to)
    }

    @Throws(YABuildException::class)
    override fun transform(task: AbstractTask, obj: Any): MutableList<*>? {
        val pp = obj as ProductsProvider

        try {
            return pp.get()
        } catch (e: ProductsProviderException) {
            throw RuntimeException(e)
        }
    }
}
