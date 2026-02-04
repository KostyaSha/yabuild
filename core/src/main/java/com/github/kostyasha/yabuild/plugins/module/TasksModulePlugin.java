package com.github.kostyasha.yabuild.plugins.module;


import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.api.action.ModifyAction;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.api.module.ModuleRegistry;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.dsl.TaskSpec;
import com.github.kostyasha.yabuild.graph.GraphTaskNode;
import com.github.kostyasha.yabuild.tasks.ProductsScriptedTask;
import com.github.kostyasha.yabuild.tasks.ScriptedTask;
import com.github.kostyasha.yabuild.utils.TaskPathResolver;
import groovy.lang.Closure;
import groovy.lang.DelegatesTo;
import groovy.transform.NamedParam;
import groovy.transform.NamedParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Access to tasks goes through "tasks" DSL object, which is Module's plugin itself.
 * We store TaskInstances that is description and meta for future Task object creation.
 * It is possible to modify tasks ahead, for this reason TaskInstance collections modifications.
 * Methods for dealing with tasks:
 * - register: stores tasks class type and task arguments.
 * - modify: changes task arguments.
 * - named: returns TaskInstance for reference.
 * And there are few helpers:
 * - registerLegacy/registerScripted
 */
public class TasksModulePlugin extends ModulePlugin {
    public static final Logger log = LoggerFactory.getLogger(TasksModulePlugin.class);

    private final ConcurrentHashMap<String, TaskInstance> tasks = new ConcurrentHashMap<>();

    private final TasksDSL tasksDSL;

    /**
     * @param name           name of this plugin. built-in as "tasks"
     * @param module         which belong this plugin.
     * @param moduleRegistry required for tasks registration, comes from Project.
     */
    public TasksModulePlugin(String name, Module module, ModuleRegistry moduleRegistry) {
        super(name, module);
        tasksDSL = new TasksDSL(moduleRegistry, module, tasks);
    }

    @Override
    public TasksDSL getDSL() {
        return tasksDSL;
    }

    public ConcurrentHashMap<String, TaskInstance> getTaskInstances() {
        return tasks;
    }

    public void applyModifications() {
        getTaskInstances().values().forEach(TaskInstance::applyModifications);
    }

    public static class TasksDSL {
        private final ModuleRegistry moduleRegistry;
        private final Module module;
        private final ConcurrentHashMap<String, TaskInstance> tasks;

        public TasksDSL(ModuleRegistry moduleRegistry, Module module,
                        ConcurrentHashMap<String, TaskInstance> tasks) {
            this.moduleRegistry = moduleRegistry;
            this.module = module;
            this.tasks = tasks;
        }

    //    /**
    //     * Creates new task.
    //     */
    //    public void create(String name, @DelegatesTo(TaskSpec.class) Closure<?> closure) {
    //        final TaskInstance taskInstance = new TaskInstance(ScriptedTask.class);
    //
    //        final TaskSpec taskSpec = bind(TaskSpec.class, closure);
    //        taskInstance.setTaskSpec(taskSpec);
    //
    //        log.debug("Name {}, closure {}", name, closure);
    //        tasks.put(name, taskInstance);
    //    }

    //    public TaskInstance register(String taskName) {
    //        // proxy task
    //        TaskInstance taskInstance = tasks.get(taskName);
    //        if (taskInstance == null) {
    //            taskInstance = new TaskInstance(null);
    //            taskInstance.setTaskName(taskName);
    //            tasks.put(taskName, taskInstance);
    //        } else {
    //            if (taskInstance.getTaskClass() != null) {
    //                throw new IllegalStateException("Already registered task " + taskName + "!");
    //            }
    //        }
    //
    //        return taskInstance;
    //    }

    //    /**
    //     * Registers scripted task, like rake's task body with a code.
    //     */
    //    public TaskInstance registerEmptyTask(String taskName,
    //                                 @DelegatesTo(TaskSpec.class) Closure<?> body) {
    //        return register(taskName, EmptyTask.class, body);
    //    }

        /**
         * Special hardcoded task named that provides minimised syntax like in rake.
         * <pre>
         *  {@code
         *  tasks.registerScripted("my_task") {
         *      logln("hello from task")
         *  }
         *  }
         * </pre>
         * or
         * <pre>
         *  {@code
         *  tasks.registerScripted("my_task", ["dependency"] ) {
         *      logln("hello from task")
         *  }
         *  }
         * </pre>
         * or
         * <pre>
         *  {@code
         *  tasks.registerScripted("my_task", ["dependency"])
         *  }
         * </pre>
         */
        public TaskInstance registerScripted(String taskName,
                                             Object... args) {
            List<Object> deps = null;
            Map<String, Object> properties = null;
            for (Object o : args) {
                if (o instanceof Closure<?> cl) {
                    properties = Map.of("exec", cl);
                } else if (o instanceof List lo) {
                    deps = lo;
                } else {
                    throw new RuntimeException("Unknown argument type: " + o.getClass());
                }
            }
            return register(taskName,
                    ScriptedTask.class,
                    null,
                    deps,
                    null,
                    null,
                    properties);
        }

        public TaskInstance registerScripted(
                @NamedParams({
                        @NamedParam(value = "depends"),
                        @NamedParam(value = "description", type = String.class),
                        @NamedParam(value = "group", type = String.class)
                })
                Map<String, Object> args,
                String taskName,
                Closure<?> exec) {
            if (exec != null) {
                args.put("exec", exec);
            }
            return register(args, taskName, ScriptedTask.class, null);
        }

        /**
         * Special hardcoded task named that provides minimised syntax like in rake.
         * <pre>
         *  {@code
         *  tasks.registerScripted("my_task", ["dep_task"]) {
         *      logln("hello from task")
         *  }
         *  }
         * </pre>
         */
    //    public TaskInstance registerScripted(String taskName,
    //                                          List dependencies,
    //                                          @DelegatesTo(TaskSpec.class) Closure<?> body) {
    //        return register(taskName, ScriptedTask.class, null, dependencies, Map.of("exec", body));
    //    }

        /**
         * Special hardcoded task named that provides minimised syntax like in rake.
         * <pre>
         *  {@code
         *  tasks.registerScripted("my_task") {
         *      logln("hello from task")
         *  }
         *  }
         * </pre>
         * or
         * <pre>
         *  {@code
         *  tasks.registerScripted("my_task", ["dependency"] ) {
         *      logln("hello from task")
         *  }
         *  }
         * </pre>
         * or
         * <pre>
         *  {@code
         *  tasks.registerScripted("my_task", ["dependency"])
         *  }
         * </pre>
         */
        public TaskInstance registerLegacy(String taskName,
                                           Object... args) {
            List<Object> deps = null;
            Map<String, Object> properties = null;
            for (Object o : args) {
                if (o instanceof Closure<?> cl) {
                    properties = Map.of("exec", cl);
                } else if (o instanceof List lo) {
                    deps = lo;
                } else {
                    throw new RuntimeException("Unknown argument type: " + o.getClass());
                }
            }
            return register(taskName,
                    ProductsScriptedTask.class,
                    null,
                    deps,
                    null,
                    null,
                    properties);
        }

        public TaskInstance registerLegacy(
                @NamedParams({
                        @NamedParam(value = "depends"),
                        @NamedParam(value = "description", type = String.class),
                        @NamedParam(value = "group", type = String.class)
                })
                Map<String, Object> args,
                String taskName,
                Closure<?> exec) {
            if (exec != null) {
                args.put("exec", exec);
            }
            return register(args, taskName, ProductsScriptedTask.class, null);
        }

        public <T extends AbstractTask> TaskInstance register(
                @NamedParams({
                        @NamedParam(value = "depends"),
                        @NamedParam(value = "description", type = String.class),
                        @NamedParam(value = "group", type = String.class)
                })
                Map<String, Object> args,
                String taskName,
                Class<T> taskClass,
                Closure<?> body) {
            final HashMap<String, Object> properties = new HashMap<>(3);
            List<Object> dependencies = null;
            if (args.containsKey("depends")) {
                final Object o = args.remove("depends");
                if (o instanceof List) {
                    dependencies = (List) o;
                } else if (o instanceof String || o instanceof TaskInstance) {
                    dependencies = new ArrayList<>(1);
                    dependencies.add(o);
                } else {
                    throw new RuntimeException("Can't use as dependency: " + o + " type: " + o.getClass());
                }
            }
            String description = null;
            if (args.containsKey("description")) {
                description = (String) args.remove("description");
            }
            String group = null;
            if (args.containsKey("group")) {
                group = (String) args.remove("group");
            }
            if (!args.isEmpty()) {
                properties.putAll(args);
            }

            return register(taskName, taskClass, body, dependencies, description, group, properties);
        }

        public <T extends AbstractTask> TaskInstance register(String taskName,
                                                              Class<T> taskClass) {
            log.debug("registering {} with class {} {}", taskName, taskClass, taskClass.getName());
            return register(taskName, taskClass, null);
        }

        public <T extends AbstractTask> TaskInstance register(String taskName,
                                                              Class<T> taskClass,
                                                              @DelegatesTo(TaskSpec.class) Closure<?> body) {
            return register(taskName, taskClass, body, null, null, null, null);
        }

        public <T extends AbstractTask> TaskInstance register(String taskName,
                                                              Class<T> taskClass,
                                                              @DelegatesTo(TaskSpec.class) Closure<?> body,
                                                              List<Object> dependencies,
                                                              String description,
                                                              String group,
                                                              Map<String, Object> properties) {
            TaskInstance ti = tasks.get(taskName);
            if (ti == null) {
                ti = new TaskInstance(module, taskClass);
                ti.setTaskName(taskName);
                tasks.put(taskName, ti);
            } else {
                if (ti.getTaskClass() != null) {
                    throw new IllegalStateException("Already registered task " + taskName + "!");
                }
                ti.setTaskClass(taskClass);
            }

            final Task annotation = taskClass.getAnnotation(Task.class);
            final Class<? extends TaskSpec> specClass = annotation.value();
            TaskSpec taskSpec;
            try {
                taskSpec = specClass.getConstructor(TaskInstance.class).newInstance(ti);
            } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                     NoSuchMethodException e) {
                throw new RuntimeException(e);
            }
            if (properties != null) {
                taskSpec.getOtherProperties().putAll(properties);
            }
            if (description != null) {
                taskSpec.setDescription(description);
            }
            if (group != null) {
                taskSpec.setGroup(group);
            }
    //        TaskSpec taskSpec = new TaskSpec(ti);
            if (body != null) {
                try {
                    module.fillBinding(body);
    //                GroovySpec.bindClosure(taskSpec, body);
                    body.setDelegate(taskSpec);
                    body.setResolveStrategy(Closure.DELEGATE_FIRST);
                    body.call(taskSpec); // set it
                    taskSpec.postBind();
                } catch (Throwable t) {
                    module.logln("Failed to register task: '", taskName, "'!");
                    throw t;
                }
            }
            if (dependencies != null) {
                taskSpec.depends(dependencies);
            }
            ti.setTaskSpec(taskSpec);

            log.debug("Name {}, closure {}", taskName, body);
            return ti;
        }

        /**
         * Groovy allows create by named args, this is an example.
         * TODO remove: overcomplicate syntax.
         */
        public <T extends AbstractTask> TaskInstance register(
                @NamedParams({
                        @NamedParam(value = "name", type = String.class, required = true),
                        @NamedParam(value = "taskClass", type = Class.class, required = true)})
                Map<String, Object> input,
                @DelegatesTo(TaskSpec.class) Closure<?> closure) {
            final String taskName = (String) input.get("taskName");
            final Class<T> taskClass = (Class<T>) input.get("taskClass");

            return register(taskName, taskClass, closure);
        }


        /**
         * Get existing (possibly in future!) task and modify it from any place(module).
         */
        public void modify(String taskPath,
                           @DelegatesTo(TaskSpec.class) Closure<TaskSpec> closure) {
            if (taskPath.startsWith("//")) {
                // TaskInstance from other module may not exist because other module is not loaded yet.
                final ModifyAction modifyAction = new ModifyAction(module, taskPath, closure);
                module.addModifyAction(modifyAction);
            } else {
                // for local task we can modification apply
                // it will be applied in the end of loading of local module.
                TaskInstance taskInstance = tasks.computeIfAbsent(taskPath, k -> new TaskInstance(module, null));
                taskInstance.setTaskName(taskPath);
                taskInstance.addModifyClosure(closure);
            }
        }

        /**
         * Gets TaskInstance that was or will be registered.
         * Useful for dependency referencing.
         */
        public TaskInstance named(String taskPath) {
            TaskInstance taskInstance;
            if (taskPath.startsWith("//")) {
                final GraphTaskNode node = TaskPathResolver.fromTaskPath(taskPath);
                // first we need to get module from module registry
                final Module taskModule = moduleRegistry.getOrCreateModule(node.getModulePath());

                taskInstance = taskModule.getTasksPlugin().getDSL().named(node.getTaskName());
            } else {
                // local to module
                taskInstance = tasks.computeIfAbsent(taskPath, k -> new TaskInstance(module, null));
                taskInstance.setTaskName(taskPath);
            }
            return taskInstance;
        }

        /**
         * Allow referencing local tasks in module DSL just as String.
         * @param name - task name string.
         * @return coressponding taskinstance.
         */
        public TaskInstance propertyMissing(String name) {
            log.debug("property missing {}", name);
            return moduleRegistry.getTaskInstance(module.getPath() + ":" + name);
        }
    }
}
