package com.github.kostyasha.yabuild.api.io.field.change;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;

import static com.github.kostyasha.yabuild.utils.ProductUtils.compareProducts;

public class IncrementalProductsProviderFieldChange implements FieldChange {
    private static final Logger log = LoggerFactory.getLogger(IncrementalProductsProviderFieldChange.class);

//    @Override
//    public boolean isAcceptable(Object target) {
//        return IncrementalProductsProvider.class == target.getClass();
//    }

    @Override
    public ChangeStatus processChange(Object newValue, Object oldValue, String fieldName) throws YABuildException {
        return processChange(newValue, oldValue, fieldName, null);
    }

    @Override
    public ChangeStatus processChange(Object newValue, Object oldValue, String fieldName, Consumer<String> explain) {
        if (!(IncrementalProductsProvider.class == newValue.getClass())) {
            return null;
        }

        IncrementalProductsProvider ipv = (IncrementalProductsProvider) newValue;
        ipv.build();

        // we don't care if it's Incremental or not, we need only product list
        if (oldValue instanceof ProductsProvider oldPP) {
            ipv.setOldProductsProvider(oldPP);
            final ChangeStatus changeStatus = compareProducts(ipv.get(), oldPP.get(), explain);
            if (changeStatus == ChangeStatus.UPTODATE) {
                log.debug("Field '{}' is {}", fieldName, changeStatus.text);
                return ChangeStatus.UPTODATE;
            }
            log.debug("Field '{}', value changed from '{}', to '{}'", fieldName, oldPP, ipv);
            return changeStatus;
        } else if (oldValue == null) {
            return ChangeStatus.NEW;
        }

        return null;
//        throw new IllegalStateException("Unmatched class: " + newValue + " for: '" + fieldName + "'");
    }
}
