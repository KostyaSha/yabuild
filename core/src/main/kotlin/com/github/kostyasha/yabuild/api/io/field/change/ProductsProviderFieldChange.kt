package com.github.kostyasha.yabuild.api.io.field.change

import com.github.kostyasha.yabuild.api.ChangeStatus
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.utils.ProductUtils
import java.util.function.Consumer

open class ProductsProviderFieldChange : FieldChange {
    //    @Override
    //    public boolean isAcceptable(Object target) {
    //        // only ProductsProvider, not IncrementalProductsProvider
    //        return ProductsProvider.class == target.getClass();
    //    }
    @Throws(YABuildException::class)
    override fun processChange(newValue: Any?, oldValue: Any?, fieldName: String?): ChangeStatus? {
        return processChange(newValue, oldValue, fieldName, null)
    }

    override fun processChange(
        newValue: Any?,
        oldValue: Any?,
        fieldName: String?,
        explain: Consumer<String>?
    ): ChangeStatus? {
        if (newValue is ProductsProvider) {
            newValue.buildForComparison(oldValue as? ProductsProvider)

            if (oldValue == null) {
                return ChangeStatus.NEW
            } else if (oldValue is ProductsProvider) {
                return ProductUtils.compareProducts(newValue.get(), oldValue.get(), explain, newValue::describeProduct)
            } else {
                throw IllegalArgumentException("Unknown old value " + oldValue + " for " + fieldName)
            }
        }

        return null
    }
}
