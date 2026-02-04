package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.ProductsBuilder;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

public class ProductsBuilderToProductsProvider implements FieldTransform<ProductsProvider>{
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof ProductsBuilder && ProductsProvider.class == to;
    }

    @Override
    public ProductsProvider transform(AbstractTask task, Object obj) throws YABuildException {
        final ProductsBuilder productsBuilder = (ProductsBuilder) obj;
        return productsBuilder.getProductsProvider().build();
    }
}
