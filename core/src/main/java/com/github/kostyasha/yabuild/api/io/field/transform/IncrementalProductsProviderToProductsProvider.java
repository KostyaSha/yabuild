package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.util.Collections;

public class IncrementalProductsProviderToProductsProvider implements FieldTransform<ProductsProvider> {
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof IncrementalProductsProvider && ProductsProvider.class == to;
    }

    @Override
    public ProductsProvider transform(AbstractTask task, Object obj) throws YABuildException {
        final IncrementalProductsProvider pp = (IncrementalProductsProvider) obj;

        return new ProductsProvider(pp.getTaskParent(), pp.get(), Collections.emptyList());
    }
}
