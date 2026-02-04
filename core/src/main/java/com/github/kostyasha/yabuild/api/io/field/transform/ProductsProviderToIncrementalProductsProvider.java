package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

public class ProductsProviderToIncrementalProductsProvider implements FieldTransform<IncrementalProductsProvider> {
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof ProductsProvider && IncrementalProductsProvider.class == to;
    }

    @Override
    public IncrementalProductsProvider transform(AbstractTask task, Object obj) {
        final ProductsProvider pp = (ProductsProvider) obj;

        try {
            return new IncrementalProductsProvider(pp.getTaskParent(), pp.get());
        } catch (YABuildException e) {
            throw new RuntimeException(e);
        }
    }
}
