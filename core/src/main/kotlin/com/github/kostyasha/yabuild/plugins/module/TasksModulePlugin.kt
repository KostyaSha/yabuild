package com.github.kostyasha.yabuild.plugins.module

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.TaskPath
import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.api.isolation.withContextLoader
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.api.action.ModifyAction
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.ModuleRegistry
import com.github.kostyasha.yabuild.dsl.ScriptActions
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy
import com.github.kostyasha.yabuild.dsl.TaskDeclaration
import com.github.kostyasha.yabuild.dsl.TaskSpec
import com.github.kostyasha.yabuild.plugins.module.TasksModulePlugin.TasksDSL
import com.github.kostyasha.yabuild.tasks.ProductsScriptedTask
import com.github.kostyasha.yabuild.tasks.ScriptedTask
import com.github.kostyasha.yabuild.utils.TaskPathResolver
import java.lang.reflect.InvocationTargetException
import java.net.URL
import java.util.ArrayList
import java.util.HashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer
import org.slf4j.Logger
import org.slf4j.LoggerFactory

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
open class TasksModulePlugin(name: String?, module: Module, moduleRegistry: ModuleRegistry) :
    ModulePlugin(name, module) {
    open val taskInstances: ConcurrentHashMap<String, TaskInstance> = ConcurrentHashMap<String, TaskInstance>()

    private val tasksDSL: TasksDSL

    /**
     * @param name           name of this plugin. built-in as "tasks"
     * @param module         which belong this plugin.
     * @param moduleRegistry required for tasks registration, comes from Project.
     */
    init {
        tasksDSL = TasksDSL(moduleRegistry, module, this.taskInstances)
    }

    override val DSL: TasksDSL get() {
        return tasksDSL
    }

    open fun applyModifications() {
        this.taskInstances.values.forEach(Consumer { obj: TaskInstance? -> obj!!.applyModifications() })
    }

    open class TasksDSL(
        private val moduleRegistry: ModuleRegistry, private val module: Module,
        private val tasks: ConcurrentHashMap<String, TaskInstance>
    ) {
        //    /**
        //     * Creates new task.
        //     */
        //    public void create(String name, @DelegatesTo(TaskSpec.class) Closure<> closure) {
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
        //            if (taskInstance.taskClass != null) {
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
        //                                 @DelegatesTo(TaskSpec.class) Closure<> body) {
        //        return register(taskName, EmptyTask.class, body);
        //    }
        /**
         * Special hardcoded task named that provides minimised syntax like in rake.
         * <pre>
         * `tasks.registerScripted("my_task") {      logln("hello from task")  }  `
        </pre> *
         * or
         * <pre>
         * `tasks.registerScripted("my_task", ["dependency"] ) {      logln("hello from task")  }  `
        </pre> *
         * or
         * <pre>
         * `tasks.registerScripted("my_task", ["dependency"])  `
        </pre> *
         */
        open fun registerScripted(
            taskName: String,
            vararg args: Any
        ): TaskInstance {
            var deps: MutableList<Any?>? = null
            var properties: MutableMap<String, Any?>? = null
            for (o in args) {
                if (ScriptActions.supports(o)) {
                    properties = java.util.Map.of<String, Any?>("exec", o)
                } else if (o is MutableList<*>) {
                    deps = o.toMutableList()
                } else {
                    throw RuntimeException("Unknown argument type: " + o.javaClass)
                }
            }
            return register<ScriptedTask>(
                taskName,
                ScriptedTask::class.java,
                null,
                deps,
                null,
                null,
                properties
            )
        }

        open fun registerScripted(
            args: MutableMap<String, Any>,
            taskName: String,
            exec: Any?
        ): TaskInstance {
            if (exec != null) {
                args.put("exec", exec)
            }
            return register<ScriptedTask>(args, taskName, ScriptedTask::class.java, null)
        }

        /**
         * Special hardcoded task named that provides minimised syntax like in rake.
         * <pre>
         * `tasks.registerScripted("my_task", ["dep_task"]) {      logln("hello from task")  }  `
        </pre> *
         */
        //    public TaskInstance registerScripted(String taskName,
        //                                          List dependencies,
        //                                          @DelegatesTo(TaskSpec.class) Closure<> body) {
        //        return register(taskName, ScriptedTask.class, null, dependencies, java.util.Map.of("exec", body));
        //    }
        /**
         * Special hardcoded task named that provides minimised syntax like in rake.
         * <pre>
         * `tasks.registerScripted("my_task") {      logln("hello from task")  }  `
        </pre> *
         * or
         * <pre>
         * `tasks.registerScripted("my_task", ["dependency"] ) {      logln("hello from task")  }  `
        </pre> *
         * or
         * <pre>
         * `tasks.registerScripted("my_task", ["dependency"])  `
        </pre> *
         */
        open fun registerLegacy(
            taskName: String,
            vararg args: Any
        ): TaskInstance {
            var deps: MutableList<Any?>? = null
            var properties: MutableMap<String, Any?>? = null
            for (o in args) {
                if (ScriptActions.supports(o)) {
                    properties = java.util.Map.of<String, Any?>("exec", o)
                } else if (o is MutableList<*>) {
                    deps = o.toMutableList()
                } else {
                    throw RuntimeException("Unknown argument type: " + o.javaClass)
                }
            }
            return register<ProductsScriptedTask>(
                taskName,
                ProductsScriptedTask::class.java,
                null,
                deps,
                null,
                null,
                properties
            )
        }

        open fun registerLegacy(
            args: MutableMap<String, Any>,
            taskName: String,
            exec: Any?
        ): TaskInstance {
            if (exec != null) {
                args.put("exec", exec)
            }
            return register<ProductsScriptedTask>(args, taskName, ProductsScriptedTask::class.java, null)
        }

        // Specs and @Task.sharedTypes from the same bundle have one identity within the module.
        // The execution loader is selected later, after DSL configuration and modifications.
        private val declarationLoaders = mutableMapOf<List<URL>, ClassLoader>()

        /** Load the task's annotated spec before binding the configuration block. */
        @JvmOverloads
        fun registerFromJar(name: String, producer: String, className: String, body: Any? = null): TaskInstance {
            val source = TaskPath.parse(module, producer)
            require(!source.path.isNullOrBlank() && !source.taskName.isNullOrBlank() && !producer.endsWith(':')) {
                "Invalid classpath producer '$producer' for $name"
            }
            val urls = module.project.builtClasspaths.resolve(module, source)
            val type = try {
                val loader = synchronized(declarationLoaders) {
                    declarationLoaders.getOrPut(urls) {
                        module.project.implementationLoader(IsolationMode.CLASSLOADER, module, className, urls = urls)
                    }
                }
                loader.loadClass(className).also {
                    if (it.protectionDomain.codeSource?.location !in urls) throw ClassNotFoundException(className)
                }
            } catch (e: ClassNotFoundException) {
                throw YABuildException("Cannot find task class $className in the output of ${source.fullPath}", e)
            }
            return withContextLoader(type.classLoader) {
                require(AbstractTask::class.java.isAssignableFrom(type) && type.isAnnotationPresent(Task::class.java)) {
                    "$className from ${source.fullPath} must extend AbstractTask and have @Task"
                }
                register(name, type.asSubclass(AbstractTask::class.java), body).also { it.builtClasspath = urls }
            }
        }

        open fun <T : AbstractTask> register(
            args: MutableMap<String, Any>,
            taskName: String,
            taskClass: Class<T>,
            body: Any?
        ): TaskInstance {
            val properties = HashMap<String, Any?>(3)
            var dependencies: MutableList<Any?>? = null
            if (args.containsKey("depends")) {
                val o: Any = args.remove("depends")!!
                if (o is MutableList<*>) {
                    dependencies = o.toMutableList()
                } else if (o is String || o is TaskInstance) {
                    dependencies = ArrayList<Any?>(1)
                    dependencies.add(o)
                } else {
                    throw RuntimeException("Can't use as dependency: " + o + " type: " + o.javaClass)
                }
            }
            var description: String? = null
            if (args.containsKey("description")) {
                description = args.remove("description") as String?
            }
            var group: String? = null
            if (args.containsKey("group")) {
                group = args.remove("group") as String?
            }
            if (!args.isEmpty()) {
                properties.putAll(args)
            }

            return register<T>(taskName, taskClass, body, dependencies, description, group, properties)
        }

        open fun <T : AbstractTask> register(
            taskName: String,
            taskClass: Class<T>
        ): TaskInstance {
            log.debug("registering {} with class {} {}", taskName, taskClass, taskClass.getName())
            return register<T>(taskName, taskClass, null)
        }

        open fun <T : AbstractTask> register(
            taskName: String,
            taskClass: Class<T>,
            body: Any?
        ): TaskInstance {
            return register<T>(taskName, taskClass, body, null, null, null, null)
        }

        open fun <T : AbstractTask> register(
            taskName: String,
            taskClass: Class<T>,
            body: Any?,
            dependencies: MutableList<Any?>?,
            description: String?,
            group: String?,
            properties: MutableMap<String, Any?>?
        ): TaskInstance {
            var ti = tasks.get(taskName)
            if (ti == null) {
                ti = TaskInstance(module, taskClass)
                ti.taskName = taskName
                tasks.put(taskName, ti)
            } else {
                check(ti.taskClass == null) { "Already registered task " + taskName + "!" }
                ti.taskClass = taskClass
            }

            ti.declaration = TaskDeclaration.capture(module.project.projectDir)
            ti.declaration?.line?.let { module.lineMapping[taskName] = it }
            val annotation = taskClass.getAnnotation<Task>(Task::class.java)
            val specClass: Class<out TaskSpec> = annotation.value.java
            val taskSpec: TaskSpec?
            try {
                taskSpec = specClass.getConstructor(TaskInstance::class.java).newInstance(ti)
            } catch (e: InstantiationException) {
                throw RuntimeException(e)
            } catch (e: IllegalAccessException) {
                throw RuntimeException(e)
            } catch (e: InvocationTargetException) {
                throw RuntimeException(e)
            } catch (e: NoSuchMethodException) {
                throw RuntimeException(e)
            }
            if (properties != null) {
                taskSpec.getOtherProperties().putAll(properties)
                if ("isolation" in properties) {
                    taskSpec.isolation = taskSpec.getOtherProperties().remove("isolation") as ClassLoadingPolicy?
                }
            }
            if (description != null) {
                taskSpec.description = description
            }
            if (group != null) {
                taskSpec.group = group
            }
            //        TaskSpec taskSpec = new TaskSpec(ti);
            if (body != null) {
                try {
                    ScriptActions.configure(body, taskSpec, module, taskSpec)
                    taskSpec.postBind()
                } catch (t: Throwable) {
                    module.logln("Failed to register task: '", taskName, "'!")
                    throw t
                }
            }
            if (dependencies != null) {
                taskSpec.depends(dependencies)
            }
            ti.taskSpec = taskSpec

            log.debug("Name {}, closure {}", taskName, body)
            return ti
        }

        /**
         * Groovy allows create by named args, this is an example.
         * TODO remove: overcomplicate syntax.
         */
        open fun <T : AbstractTask> register(
            input: MutableMap<String, Any?>,
            closure: Any
        ): TaskInstance {
            val taskName = input["taskName"] as String
            val taskClass = (input["taskClass"] as Class<*>).asSubclass(AbstractTask::class.java)

            return register(taskName, taskClass, closure)
        }

        /**
         * Get existing (possibly in future!) task and modify it from any place(module).
         */
        open fun modify(
            taskPath: String,
            closure: Any
        ) {
            if (taskPath.startsWith("//")) {
                // TaskInstance from other module may not exist because other module is not loaded yet.
                val modifyAction = ModifyAction(module, taskPath, closure)
                module.addModifyAction(modifyAction)
            } else {
                // for local task we can modification apply
                // it will be applied in the end of loading of local module.
                val taskInstance = tasks.computeIfAbsent(taskPath) { k: String? -> TaskInstance(module, null) }
                taskInstance.taskName = taskPath
                taskInstance.addModifyClosure(closure)
            }
        }

        /**
         * Gets TaskInstance that was or will be registered.
         * Useful for dependency referencing.
         */
        open fun named(taskPath: String): TaskInstance {
            val taskInstance: TaskInstance?
            if (taskPath.startsWith("//")) {
                val node = TaskPathResolver.fromTaskPath(taskPath)
                // first we need to get module from module registry
                val taskModule = moduleRegistry.getOrCreateModule(node.modulePath!!)

                taskInstance = taskModule.tasksPlugin.DSL.named(node.taskName!!)
            } else {
                // local to module
                taskInstance = tasks.computeIfAbsent(taskPath) { k: String? -> TaskInstance(module, null) }
                taskInstance.taskName = taskPath
            }
            return taskInstance
        }

        /**
         * Allow referencing local tasks in module DSL just as String.
         * @param name - task name string.
         * @return coressponding taskinstance.
         */
        open fun propertyMissing(name: String?): TaskInstance? {
            log.debug("property missing {}", name)
            return moduleRegistry.getTaskInstance(module.getPath() + ":" + name)
        }
    }

    companion object {
        @JvmField
        val log: Logger = LoggerFactory.getLogger(TasksModulePlugin::class.java)
    }
}
