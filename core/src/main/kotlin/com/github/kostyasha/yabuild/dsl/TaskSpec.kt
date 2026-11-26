package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.TaskInstancesDependency
import com.github.kostyasha.yabuild.api.TaskPath
import com.github.kostyasha.yabuild.api.io.DirectoryBuilder
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsBuilder
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy
import com.github.kostyasha.yabuild.api.isolation.withContextLoader
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.exceptions.inputFailure
import java.lang.reflect.Field
import java.util.ArrayList
import java.util.Arrays
import org.apache.commons.lang3.reflect.FieldUtils
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * Closure that configures TaskInstance internals:
 * - description
 * - dependency
 * - group
 * - user input field values
 */
open class TaskSpec(taskInstance: TaskInstance) : GroovySpec() {
    var isolation: ClassLoadingPolicy? = null

    @JvmField
    protected val taskInstance: TaskInstance
    @JvmField
    protected var contextModule: Module? = null

    /**
     * Set taskDescription.
     */
    /**
     * Dependcy via `task("path")` in DSL.
     * <pre>
     * field = task('taskname').
    </pre> *
     */
    //    public TaskDependency task(String task) {
    //        depends.add(task);
    //        return new TaskDependency(contextModule, task);
    //    }
    @JvmField
    var description: String? = null

    /**
     * Tasks could be grouped.
     */
    @JvmField
    var group: String? = null

    @JvmField
    val depends: MutableList<String> = ArrayList()

    /**
     * @param taskInstance for wich we fill this TaskSpec.
     */
    init {
        this.taskInstance = taskInstance
    }

    open fun setContextModule(contextModule: Module?) {
        this.contextModule = contextModule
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
    //                        return taskInstance.module.getPath() + ":" + name;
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
     * "taskname" - local to module path.
     * "//path" - full path.
     * - TaskInstance:
     * "tasks.myTask" - depend on myTask
    </pre> *
     */
    open fun depends(vararg dependencies: Any?) {
        log.debug("depends() tasks: {}", *dependencies)
        Arrays.stream<Any?>(dependencies)
            .forEach { obj: Any? ->
                if (obj is String) {
                    val name = obj
                    if (contextModule != null) {
                        depends.add(TaskPath.parse(contextModule!!, name).fullPath)
                    } else {
                        depends.add(TaskPath.parse(taskInstance.module!!, name).fullPath)
                    }
                } else if (obj is TaskInstance) {
                    depends.add(obj.fullPath)
                } else if (obj is TaskInstancesDependency) {
                    depends(obj.taskInstances)
                } else if (obj is List<*>) {
                    obj.forEach { dependency -> depends(dependency) }
                } else {
                    throw inputFailure(taskInstance.fullPath, taskInstance.declaration, "depends", null, obj,
                        expected = "a task path, task reference, or list of dependencies")
                }
            }
    }

    /**
     * Loads files into 'Product's from file system.
     */
    open fun products(): IncrementalProductsProvider {
        return IncrementalProductsProvider(taskInstance.module!!)
    }

    open fun incrementalProducts(): ProductsProvider {
        return ProductsProvider(taskInstance.module!!)
    }

    open fun productsBuilder(): ProductsBuilder {
        return ProductsBuilder.newProductsBuilder(taskInstance.module!!)
    }

    open fun dir(dir: String): DirectoryBuilder {
        return DirectoryBuilder(taskInstance.module!!, dir)
    }

    /**
     * Key-value properties is what we define for task arguments.
     */
    override fun propertyMissing(name: String, value: Any?) {
        // wouldn't work correct when property is defined in user's custom TaskSpec.
        try {
            contributeDepends(value)
        } catch (e: Exception) {
            throw inputFailure(taskInstance.fullPath, taskInstance.declaration, name, inputField(name), value,
                "Could not determine input dependencies", e)
        }
        super.propertyMissing(name, value)
    }

    /** Validate a typed assignment while the task registration is still being configured. */
    fun setTypedInput(name: String, value: Any?) {
        if (inputField(name) == null) {
            throw inputFailure(taskInstance.fullPath, taskInstance.declaration, name, null, value)
        }
        propertyMissing(name, value)
    }

    private fun inputField(name: String): Field? =
        taskInstance.taskClass?.takeIf { name.isNotBlank() }?.let { FieldUtils.getField(it, name, true) }
            ?.takeIf { it.isAnnotationPresent(Input::class.java) }

    /**
     * access to plugin
     *
     * @param name
     */
    open fun propertyMissing(name: String): Any {
        val modulePlugin = taskInstance.module!!.findModulePlugin(name)
        if (modulePlugin != null) {
            val dslObject = withContextLoader(modulePlugin.executionLoader) { modulePlugin.DSL }
            if (dslObject != null) {
                return dslObject
            }
        }

        throw YABuildException("unknown variable: " + name)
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
    open fun contributeDepends(value: Any?) {
        if (value is MutableCollection<*>) {
            for (o in value) {
                contributeDepends(o)
            }
        } else if (value is TaskInstance) {
            depends(value)
        } else if (value is TaskInstancesDependency) {
            depends(value.taskInstances)
        }
    }

    open fun getDescription() = description

    open fun setDescription(value: String?) { description = value }

    open fun getGroup() = group

    open fun setGroup(value: String?) { group = value }

    open fun getDepends() = depends

    companion object {
        @JvmField
        val log: Logger = LoggerFactory.getLogger(TaskSpec::class.java)
    }
}
