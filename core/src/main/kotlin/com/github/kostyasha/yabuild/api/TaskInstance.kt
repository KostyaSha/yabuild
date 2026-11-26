package com.github.kostyasha.yabuild.api

import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.api.isolation.withContextLoader
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.dsl.ScriptActions
import com.github.kostyasha.yabuild.dsl.TaskDeclaration
import com.github.kostyasha.yabuild.dsl.TaskSpec
import java.net.URL
import java.util.ArrayList

/** A task registration can be referenced before its implementation is known. */
open class TaskInstance(open val module: Module?, open var taskClass: Class<out AbstractTask>?) {
    internal var builtClasspath: List<URL> = emptyList()

    var declaration: TaskDeclaration? = null
        internal set

    open var taskName: String? = null

    /**
     * If it null, then task was not registered.
     */
    open var taskSpec: TaskSpec? = null

    private var createdTask: AbstractTask? = null
    @get:Synchronized
    open val task: AbstractTask
        get() = createdTask ?: createTask().also { createdTask = it }

    @Synchronized
    open fun setTask(value: AbstractTask?) {
        createdTask = value
    }

    private val modifyClosures: MutableList<Any> = ArrayList()
    private val dependencies: MutableList<TaskInstance> = ArrayList()

    /**
     * Creates Task and wires it's dependencies.
     * Initialise fields only before task execution when it's deps are built.
     */
    @Synchronized
    open fun createTask(): AbstractTask {
        val taskClass = this.taskClass
        try {
            // materialize task object
            checkNotNull(taskClass) { "Task " + taskName + " wasn't registered" }

            val owner = checkNotNull(module) { "Can't create a real Task, because TaskInstance contains null module!" }
            val policy = taskSpec?.isolation ?: owner.isolation ?: owner.project.configuredIsolation
                ?: if (builtClasspath.isEmpty()) IsolationMode.NONE else IsolationMode.CLASSLOADER
            val loader = owner.project.implementationLoader(policy, owner, taskClass.name, taskClass, builtClasspath)
            val task = withContextLoader(loader) {
                loader.loadClass(taskClass.name).asSubclass(AbstractTask::class.java).getDeclaredConstructor().newInstance()
            }
            task.executionLoader = loader
            task.isolationId = policy.id
            setTask(task)
            task.declaration = declaration
            task.taskName = taskName
            task.setModule(owner)

            taskSpec?.let { spec ->
                task.description = spec.description
                task.otherProperties = spec.getOtherProperties()
                spec.getOtherProperties().values.filterIsInstanceTo(dependencies)
            }
            for (dependency in dependencies) {
                task.addDepends(owner.project.moduleRegistry.getTask(dependency.fullPath))
            }
            return task
        } catch (e: Throwable) {
            throw RuntimeException("Task name: " + taskName, e)
        }
    }

    open fun addModifyClosure(closure: Any) {
        modifyClosures.add(closure)
    }

    /**
     * Must be applied before tasks dependency resolution as it may change deps.
     */
    open fun applyModifications() {
        val spec = checkNotNull(taskSpec) { "Task '" + taskName + "' not registered!" }

        modifyClosures.forEach { ScriptActions.invoke(it, spec, spec) }
    }

    open val fullPath: String
        get() = module!!.getPath() + ":" + taskName

    open fun adddepends(vararg instances: TaskInstance) {
        dependencies.addAll(instances)
    }

}
