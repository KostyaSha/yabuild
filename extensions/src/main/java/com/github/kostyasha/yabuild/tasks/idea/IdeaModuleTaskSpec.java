package com.github.kostyasha.yabuild.tasks.idea;

import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.dsl.TaskSpec;

import java.util.Map;

import static com.github.kostyasha.yabuild.tasks.idea.IdeaDependency.Scope.COMPILE;

public class IdeaModuleTaskSpec extends TaskSpec {
    IdeaDependenciesProvider deps = new IdeaDependenciesProvider();

    public IdeaModuleTaskSpec(TaskInstance taskInstance) {
        super(taskInstance);
    }

    public void libs(Map<String, Object> params, TaskInstance ti) {
        final ProductsProvider productsProvider = new ProductsProvider(taskInstance.getModule());
        productsProvider.addFutureProduct(ti);
        libs(params, productsProvider);
    }

    public void libs(Map<String, Object> params, ProductsProvider libs) {
        Boolean exported = (Boolean) params.getOrDefault("exported", false);
        IdeaDependency.Scope scope = (IdeaDependency.Scope) params.getOrDefault("scope", COMPILE);
        deps.addIdeaDependency(new IdeaLibDependency(libs, scope, exported));
    }

    public void modules(Map<String, Object> params, TaskInstance ti) {
        Boolean exported = (Boolean) params.getOrDefault("exported", false);
        IdeaDependency.Scope scope = (IdeaDependency.Scope) params.getOrDefault("scope", COMPILE);

        final String absolutePath = ti.getModule().getModuleDir().getAbsolutePath();
        final String taskName = ti.getTaskName();
        deps.addIdeaDependency(new IdeaTaskNameDependency(absolutePath, taskName, scope ,exported));
    }

//    public void testLibs(Map params, Object libs) {
//        if (libs instanceof List lo) {
////            deps.add(new IdeaModuleSources(lo, null, null));
//        }
//
//        final ArrayList<Object> lo = new ArrayList<>();
//        lo.add(libs);
////        deps.add(new IdeaModuleSources(lo, null, null));
//    }

//    @Override
//    public void contributedepends(Object value) {
//        super.contributedepends(value);
//    }


    @Override
    public void postBind() {
        otherProperties.put("deps", deps);
        depends(deps.getTaskInstances());
    }
}
