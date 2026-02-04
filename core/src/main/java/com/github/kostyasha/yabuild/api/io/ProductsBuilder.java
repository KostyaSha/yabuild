package com.github.kostyasha.yabuild.api.io;

import com.github.kostyasha.yabuild.api.TaskParent;
import com.github.kostyasha.yabuild.api.io.filter.Filter;
import com.github.kostyasha.yabuild.api.io.filter.IncludeDir;

import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

public class ProductsBuilder {
    private transient final TaskParent module;

    transient List<Filter> actions = new LinkedList<>();

    public static ProductsBuilder newProductsBuilder(TaskParent context) {
        return new ProductsBuilder(context);
    }

    public ProductsBuilder(TaskParent module) {
        this.module = module;
    }

//    /**
//     * Sets path under module context.
//     */
//    public ProductsBuilder from(String baseDir) {
//        this.baseDir = baseDir;
//        return this;
//    }

    /**
     * Marks what should be included from the basedir.
     */
    public ProductsBuilder includeDir(String includeDir) {
        actions.add(new IncludeDir(includeDir));
        return this;
    }

//    public ProductsBuilder from(String subDir, String includeDir) {
//        actions.add(new IncludeDir(module.dir(subDir), includeDir));
//        return this;
//    }

    public IncrementalProductsProvider incremental() {
        return new IncrementalProductsProvider(module, Collections.emptyList(), actions);
    }

//    public ProductsProvider nonIncremental() {
//        return new ProductsProvider(module, Collections.emptyList(), actions);
//    }
    public ProductsProvider getProductsProvider() {
        return new ProductsProvider(module, Collections.emptyList(), actions);
    }
}
