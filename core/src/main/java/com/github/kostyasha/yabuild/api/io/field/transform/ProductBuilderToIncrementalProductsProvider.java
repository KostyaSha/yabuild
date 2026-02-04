package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider;
import com.github.kostyasha.yabuild.api.io.ProductsBuilder;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

public class ProductBuilderToIncrementalProductsProvider implements FieldTransform<IncrementalProductsProvider>{
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof ProductsBuilder && IncrementalProductsProvider.class == to;

    }

    @Override
    public IncrementalProductsProvider transform(AbstractTask task, Object obj) throws YABuildException {
        final ProductsBuilder productsBuilder = (ProductsBuilder) obj;
        return productsBuilder.incremental();
    }
}
