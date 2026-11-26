package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.utils.ProductUtils

open class ListToIncrementalProductsProviderTransform : FieldTransform<IncrementalProductsProvider> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is MutableList<*> && IncrementalProductsProvider::class.java.isAssignableFrom(to)
    }

    override fun transform(task: AbstractTask, obj: Any): IncrementalProductsProvider {
//        if (obj instanceof List lo) {
//            for (Object o : lo) {
//                if (!(o instanceof Product)) {
//                    throw new RuntimeException("Not a product: " + o);
//                }
//            }
//        }
//        final List<Product> productsList = (List<Product>) obj;

        val productsList = ProductUtils.expand(obj)

        //        return new ProductsProvider(task.getModule(), productsList, Collections.emptyList());
        val ip = IncrementalProductsProvider(task.getModule(), productsList)

        return ip
    }
}
