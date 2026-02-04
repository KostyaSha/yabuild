package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static com.github.kostyasha.yabuild.utils.ProductUtils.expand;

public class SetToProductsProviderTransform implements FieldTransform<ProductsProvider> {
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof Set<?> && ProductsProvider.class.isAssignableFrom(to);
    }

    @Override
    public ProductsProvider transform(AbstractTask task, Object obj) throws YABuildException {
        final List<Product> productsList = expand(obj);

        return new ProductsProvider(task.getModule(), productsList, Collections.emptyList());
    }
}
