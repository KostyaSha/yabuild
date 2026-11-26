package com.github.kostyasha.yabuild.api.io.field.change;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.util.function.Consumer;

import static com.github.kostyasha.yabuild.utils.ProductUtils.compareProducts;

public class ProductsProviderFieldChange implements FieldChange {
//    @Override
//    public boolean isAcceptable(Object target) {
//        // only ProductsProvider, not IncrementalProductsProvider
//        return ProductsProvider.class == target.getClass();
//    }

    @Override
    public ChangeStatus processChange(Object newValue, Object oldValue, String fieldName) throws YABuildException {
        return processChange(newValue, oldValue, fieldName, null);
    }

    @Override
    public ChangeStatus processChange(Object newValue, Object oldValue, String fieldName, Consumer<String> explain) {
        if (newValue instanceof ProductsProvider pp) {
            pp.build();

            if (oldValue == null) {
                return ChangeStatus.NEW;
            } else if (oldValue instanceof ProductsProvider oldPP) {
                return compareProducts(pp.get(), oldPP.get(), explain);
            } else {
                throw new IllegalArgumentException("Unknown old value " + oldValue + " for " + fieldName);
            }
        }

        return null;
    }
}
