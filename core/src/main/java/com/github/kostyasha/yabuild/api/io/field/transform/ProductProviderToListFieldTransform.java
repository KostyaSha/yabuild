package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.exceptions.ProductsProviderException;

import java.util.List;

public class ProductProviderToListFieldTransform implements FieldTransform<List<?>> {
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof ProductsProvider
               && List.class.isAssignableFrom(to);
    }

    @Override
    public List<?> transform(AbstractTask task, Object obj) throws YABuildException {
        final ProductsProvider pp = (ProductsProvider) obj;

        try {
            return pp.get();
        } catch (ProductsProviderException e) {
            throw new RuntimeException(e);
        }
    }
}
