package com.github.kostyasha.yabuild.api.io;

import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.api.TaskInstancesDependency;
import com.github.kostyasha.yabuild.api.TaskParent;
import com.github.kostyasha.yabuild.api.io.filter.Filter;
import com.github.kostyasha.yabuild.api.io.filter.IncludeFilter;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.exceptions.ProductException;
import com.github.kostyasha.yabuild.exceptions.ProductsProviderException;

import java.io.File;
import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

import static com.github.kostyasha.yabuild.utils.ProductUtils.expand;
import static com.github.kostyasha.yabuild.utils.ProductUtils.verifyListContainsProducts;

/**
 * Holds List of products as a result for Task @Input or @Output.
 * Before fields initialization contains definitions for future materialized products.
 * I.e.:
 * -
 */
public class ProductsProvider implements InputProvider<List<Product>>, TaskInstancesDependency, Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private transient final TaskParent taskParent;

    transient List<Filter> actions = new LinkedList<>();
//    transient private String baseDir = "";
    transient List<Object> futureProducts = new ArrayList<>();

    protected List<Product> products = new ArrayList<>();

    public ProductsProvider(TaskParent taskParent, List<Product> products, List<Filter> actions) {
        this.taskParent = taskParent;
        verifyListContainsProducts(products);
        this.products.addAll(products);
        this.actions = actions;
    }

    public ProductsProvider(TaskParent taskParent, List<Product> products) {
        this.taskParent = taskParent;
        this.products = products;
    }

    public ProductsProvider(Module module) {
        this.taskParent = module;
    }

//    public ProductsProvider(TaskParent module,List<Filter> actions) {
//        this.module = module;
//        this.baseDir = baseDir;
//        this.actions = actions;
//    }

    /**
     * Must be called only when all dependencies are built.
     * @return
     * @throws YABuildException
     */
    public synchronized ProductsProvider build() throws YABuildException {
        if (products != null && !products.isEmpty()) {
            return this;
        }

        // start with empty array for reruns
        this.products = new ArrayList<>();

        // fill products from the file definitions
        final File baseDir = taskParent.dir("");
        for (Filter filter : actions) {
            if (filter instanceof IncludeFilter) {
                try {
                    ((IncludeFilter) filter).apply(products, baseDir);
                } catch (IOException e) {
                    throw new ProductsProviderException(e);
                }
            }
        }
        actions.clear();

        for (Object o : futureProducts) {
            products.addAll(expand(o));
        }
        futureProducts.clear();

        for (Product product : products) {
            try {
                product.fingerprint();
            } catch (ProductException e) {
                throw new ProductsProviderException(e);
            }
        }
        return this;
    }

    public synchronized List<Product> get() throws YABuildException {
        if (products == null) {
            build();
        }
        return products;
    }

    public boolean isEmpty() throws YABuildException {
        return get().isEmpty();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder("ProductsProvider{");
        sb.append("products=").append(products);
        sb.append('}');
        return sb.toString();
    }

    public TaskParent getTaskParent() {
        return taskParent;
    }

    @Override
    public List<TaskInstance> getTaskInstances() {
        final ArrayList<TaskInstance> deps = new ArrayList<>();
        for (Object o : futureProducts) {
            if (o instanceof TaskInstance ti) {
                deps.add(ti);
            } else if (o instanceof Product) {
                // do nothing
            } else if (o instanceof TaskInstancesDependency tid) {
                deps.addAll(tid.getTaskInstances());
            } else {
                throw new RuntimeException("Unkown dependency type");
            }
        }
        return deps;
    }

    public void addFutureProduct(Object obj) {
        futureProducts.add(obj);
    }
}
