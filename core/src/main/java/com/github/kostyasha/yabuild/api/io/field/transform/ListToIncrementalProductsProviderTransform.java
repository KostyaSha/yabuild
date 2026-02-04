package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider;
import com.github.kostyasha.yabuild.api.io.Product;

import java.util.List;

import static com.github.kostyasha.yabuild.utils.ProductUtils.expand;

public class ListToIncrementalProductsProviderTransform implements FieldTransform<IncrementalProductsProvider> {
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof List && IncrementalProductsProvider.class.isAssignableFrom(to);
    }

    @Override
    public IncrementalProductsProvider transform(AbstractTask task, Object obj) {
//        if (obj instanceof List lo) {
//            for (Object o : lo) {
//                if (!(o instanceof Product)) {
//                    throw new RuntimeException("Not a product: " + o);
//                }
//            }
//        }
//        final List<Product> productsList = (List<Product>) obj;

        final List<Product> productsList = expand(obj);

//        return new ProductsProvider(task.getModule(), productsList, Collections.emptyList());

        final IncrementalProductsProvider ip = new IncrementalProductsProvider(task.getModule(), productsList);

        return ip;
    }
}
