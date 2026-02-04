package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.dsl.GroovySpec;
import com.github.kostyasha.yabuild.tasks.ProductsScriptedTask;

import java.util.ArrayList;
import java.util.List;

public class ProductsScriptedTaskSpec extends GroovySpec {

    private final ProductsScriptedTask task;
    List<Object> t = new ArrayList<>();


    public ProductsScriptedTaskSpec(ProductsScriptedTask task) {
        this.task = task;
    }

    public List<Object> taskDeps() {
        return task.taskDeps();
    }
}
