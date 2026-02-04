package com.github.kostyasha.yabuild.dsl;

import com.github.kostyasha.yabuild.api.TaskInstancesDependency;
import com.github.kostyasha.yabuild.api.TaskPath;
import com.github.kostyasha.yabuild.api.io.DirectoryBuilder;
import com.github.kostyasha.yabuild.api.io.ProductsBuilder;
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * Closure that configures TaskInstance internals:
 * - description
 * - dependency
 * - group
 * - user input field values
 */
public class TaskSpec extends GroovySpec {
    public static final Logger log = LoggerFactory.getLogger(TaskSpec.class);

    protected final TaskInstance taskInstance;
    protected Module contextModule = null;

    protected String description;
    protected String group;

    protected final List<String> depends = new ArrayList<>();

    /**
     * @param taskInstance for wich we fill this TaskSpec.
     */
    public TaskSpec(TaskInstance taskInstance) {
        this.taskInstance = taskInstance;
    }

    public void setContextModule(Module contextModule) {
        this.contextModule = contextModule;
    }

//    /**
//     * Format:
//     * "taskname" local to module path.
//     * "//path" - full path.
//     */
//    public void depends(String... taskNames) {
//        final List<String> deps = Arrays.stream(taskNames)
//                .map(name -> {
//                    if (name.startsWith("//")) {
//                        return name;
//                    } else if (contextModule != null) {
//                        return contextModule.getPath() + ":" + name;
//                    } else {
//                        return taskInstance.getModule().getPath() + ":" + name;
//                    }
//                })
//                .toList();
//        log.debug("depends() tasks: {}", deps);
//        depends.addAll(deps);
//    }

    /**
     * <pre>
     * Format:
     * - String:
     *      "taskname" - local to module path.
     *      "//path" - full path.
     * - TaskInstance:
     *      "tasks.myTask" - depend on myTask
     * </pre>
     */
    public void depends(Object... dependencies) {
        log.debug("depends() tasks: {}", dependencies);
        Arrays.stream(dependencies)
                .forEach(obj -> {
                    if (obj instanceof String) {
                        String name = (String) obj;
                        if (contextModule != null) {
                            depends.add(TaskPath.parse(contextModule, name).getFullPath());
                        } else {
                            depends.add(TaskPath.parse(taskInstance.getModule(), name).getFullPath());
                        }
                    } else if (obj instanceof TaskInstance ti) {
                        depends.add(ti.getFullPath());
                    } else if (obj instanceof TaskInstancesDependency tid) {
                        depends(tid.getTaskInstances());
                    } else if (obj instanceof List lo) {
                        lo.forEach(this::depends);
                    } else {
                        throw new IllegalArgumentException("Unknown task dependency '" + obj + "' type: " + obj.getClass());
                    }
                });
    }

    public List<String> getDepends() {
        return depends;
    }

    /**
     * Dependcy via `task("path")` in DSL.
     * <pre>
     *  field = task('taskname').
     * </pre>
     */
//    public TaskDependency task(String task) {
//        depends.add(task);
//        return new TaskDependency(contextModule, task);
//    }
    public String getDescription() {
        return description;
    }

    /**
     * Set taskDescription.
     */
    public void setDescription(String description) {
        this.description = description;
    }

    public String getGroup() {
        return group;
    }

    /**
     * Tasks could be grouped.
     */
    public void setGroup(String group) {
        this.group = group;
    }

    /**
     * Loads files into 'Product's from file system.
     */
    public IncrementalProductsProvider products() {
        return new IncrementalProductsProvider(taskInstance.getModule());
    }

    public ProductsProvider incrementalProducts() {
        return new ProductsProvider(taskInstance.getModule());
    }

    public ProductsBuilder productsBuilder() {
        return ProductsBuilder.newProductsBuilder(taskInstance.getModule());
    }

    public DirectoryBuilder dir(String dir) {
        return new DirectoryBuilder(taskInstance.getModule(), dir);
    }

    /**
     * Key-value properties is what we define for task arguments.
     */
    @Override
    public void propertyMissing(String name, Object value) {
        // wouldn't work correct when property is defined in user's custom TaskSpec.
        contributeDepends(value);
        super.propertyMissing(name, value);
    }

    /**
     * access to plugin
     *
     * @param name
     */
    public Object propertyMissing(String name) {
        ModulePlugin modulePlugin = taskInstance.getModule().findModulePlugin(name);
        if (modulePlugin != null) {
            Object dslObject = modulePlugin.getDSL();
            if (dslObject != null) {
                return dslObject;
            }
        }

        throw new YABuildException("unknown variable: " + name);
    }

//    /**
//     * lookup registered named services.
//     * @return
//     */
//    public Object propertyMissing(String name) {
//        log.debug("Property missing: {}", name);
//        final ModuleService service = contextModule.findService(name);
//        if (service == null) {
//            throw new MissingMethodException("Missing method " + name, getClass(), null);
//        }
//        return service;
//    }

    /**
     * Adding dependency from value if it's dependency.
     */
    public void contributeDepends(Object value) {
        if (value instanceof Collection<?> cl) {
            for (Object o : cl) {
                contributeDepends(o);
            }
        } else if (value instanceof TaskInstance) {
            depends(value);
        } else if (value instanceof TaskInstancesDependency tid) {
            depends(tid.getTaskInstances());
        }
    }
}
