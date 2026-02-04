package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsBuilder;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import groovy.lang.Closure;

import java.util.ArrayList;
import java.util.List;

/**
 * This type of scripted may return only Products.
 */
@Task(incremental = true)
public class ProductsScriptedTask extends AbstractTask {
    @Input(required = false)
    boolean runAlways = true;

    @Input(required = false)
    public Closure exec;

    public Closure<?> getExec() {
        return exec;
    }

    @Output
    List<Product> bucket;

    List<Object> t = new ArrayList<>();

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        if (exec != null) {
//            final ProductsScriptedTaskSpec spec = new ProductsScriptedTaskSpec(this);
            // execute method in context of this Task
            // then '$taskName' will resolve
            exec.setDelegate(this);

            exec.setResolveStrategy(Closure.DELEGATE_FIRST);
            exec.call(this);

            bucket = expandProducts(t);
        }
    }

    public ProductsBuilder productsBuilder() {
        return ProductsBuilder.newProductsBuilder(getModule());
    }
}
