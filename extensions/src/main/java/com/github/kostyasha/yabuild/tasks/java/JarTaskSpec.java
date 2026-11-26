package com.github.kostyasha.yabuild.tasks.java;

import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.dsl.TaskSpec;

public class JarTaskSpec extends TaskSpec {
    public JarTaskSpec(TaskInstance task) {
        super(task);
    }

    public void fromScope(String scope) {
        propertyMissing("sourceScope", scope);
    }

    public void name(String value) {
        propertyMissing("name", value);
    }

    public void classes(ProductsProvider products) {
        propertyMissing("classes", products);
    }
}
