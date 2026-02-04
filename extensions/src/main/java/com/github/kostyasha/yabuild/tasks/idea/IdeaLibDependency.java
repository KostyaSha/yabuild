package com.github.kostyasha.yabuild.tasks.idea;

import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.api.TaskInstancesDependency;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;

import java.io.Serial;
import java.util.List;

public class IdeaLibDependency extends IdeaDependency implements TaskInstancesDependency {
    @Serial
    private static final long serialVersionUID = 1L;

    // may have references to tasks
    ProductsProvider libs;

    public IdeaLibDependency(ProductsProvider libs, Scope scope, Boolean exported) {
        super(scope, exported);
        this.libs = libs;
    }

    public ProductsProvider getLibs() {
        return libs;
    }

    @Override
    public List<TaskInstance> getTaskInstances() {
        return libs.getTaskInstances();
    }

}
