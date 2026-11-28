package com.github.kostyasha.yabuild.api.io.field.change

import com.github.kostyasha.yabuild.api.ChangeStatus
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.utils.ProductUtils
import java.util.function.Consumer
import org.slf4j.Logger
import org.slf4j.LoggerFactory

open class IncrementalProductsProviderFieldChange : FieldChange {
    //    @Override
    //    public boolean isAcceptable(Object target) {
    //        return IncrementalProductsProvider.class == target.getClass();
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
        if (IncrementalProductsProvider::class.java != newValue?.javaClass) {
            return null
        }

        val ipv = newValue as IncrementalProductsProvider
        ipv.buildForComparison(oldValue as? ProductsProvider)

        // we don't care if it's Incremental or not, we need only product list
        if (oldValue is ProductsProvider) {
            ipv.setOldProductsProvider(oldValue)
            val changeStatus = ProductUtils.compareProducts(ipv.get(), oldValue.get(), explain)
            if (changeStatus == ChangeStatus.UPTODATE) {
                log.debug("Field '{}' is {}", fieldName, changeStatus.text)
                return ChangeStatus.UPTODATE
            }
            log.debug("Field '{}', value changed from '{}', to '{}'", fieldName, oldValue, ipv)
            return changeStatus
        } else if (oldValue == null) {
            return ChangeStatus.NEW
        }

        return null
        //        throw new IllegalStateException("Unmatched class: " + newValue + " for: '" + fieldName + "'");
    }

    companion object {
        private val log: Logger = LoggerFactory.getLogger(IncrementalProductsProviderFieldChange::class.java)
    }
}
