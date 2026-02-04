package com.github.kostyasha.yabuild.api.io;

import com.github.kostyasha.yabuild.api.TaskParent;
import com.github.kostyasha.yabuild.api.io.filter.Filter;
import com.github.kostyasha.yabuild.api.module.Module;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Serial;
import java.util.Collections;
import java.util.List;

import static com.github.kostyasha.yabuild.utils.ProductUtils.verifyMetaCollision;

/**
 * Provides current input and previous.
 * TODO refactor and add new/added/changed/deleted lists.
 */
public class IncrementalProductsProvider extends ProductsProvider {
    public static final Logger log = LoggerFactory.getLogger(IncrementalProductsProvider.class);

    @Serial
    private static final long serialVersionUID = 1L;

    transient ProductsProvider oldProvider;

    public void setOldProductsProvider(ProductsProvider oldProvider) {
        this.oldProvider = oldProvider;
    }

    public IncrementalProductsProvider(TaskParent module, List<Product> products) {
        super(module, products, Collections.emptyList());
    }

    public IncrementalProductsProvider(TaskParent module, List<Product> products, List<Filter> actions) {
        super(module, products, Collections.emptyList());
    }

    public IncrementalProductsProvider(Module module) {
        super(module);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder("IncrementalProductsProvider{");
        sb.append("products=").append(products);
        sb.append('}');
        return sb.toString();
    }

}
