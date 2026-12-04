package com.github.kostyasha.yabuild.api.module

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.action.ModifyAction
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.utils.TaskPathResolver
import java.util.ArrayList
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer

/**
 * The place (in Project) where all modules are registered.
 */
open class ModuleRegistry(project: Project) {
    private val project: Project

    // module fullpath -> module object
    open val allModules: MutableMap<String, Module> = ConcurrentHashMap<String, Module>()
    private val moduleProjects = mutableMapOf<String, Project>()

    @Synchronized
    internal fun setModuleProject(path: String, owner: Project) {
        val previous = moduleProjects.putIfAbsent(path, owner)
        if (previous != null && previous !== owner) throw YABuildException("Duplicate project or module path '$path'")
    }

    /**
     * One module may want modify something in other module.
     * While loading this module other may not be still loaded,
     * so we save modification and apply after loading everything.
     */
    private val modifyActions: MutableList<ModifyAction> = ArrayList()

    init {
        this.project = project
    }

    @Synchronized
    @Throws(YABuildException::class)
    open fun register(path: String, module: Module) {
        if (allModules.containsKey(path)) {
            throw YABuildException("Module '" + path + "' is already registered!")
        }
        allModules.put(path, module)
    }

    @Synchronized
    open fun getOrCreateModule(moduleFullPath: String): Module {
        val path = TaskPathResolver.normalizeToAbsolutePath(moduleFullPath)
        return allModules.getOrPut(path) {
            val owner = moduleProjects[path] ?: project
            val relative = path.removePrefix(owner.rootModulePath).trimStart('/')
            Module(TaskPathResolver.getChild(relative), owner, owner.dir(relative)).also { it.setPath(path) }
        }
    }

    // A module that builds a plugin can also be included normally or requested by several consumers.
    private val configured = mutableMapOf<String, CompletableFuture<Module>>()
    private val owners = mutableMapOf<String, Thread>()
    private val waitingFor = mutableMapOf<Thread, String>()

    internal fun loadOnce(path: String, configure: (Module) -> Unit): Module {
        val key = TaskPathResolver.normalizeToAbsolutePath(path)
        val thread = Thread.currentThread()
        val future: CompletableFuture<Module>
        val owner: Boolean
        synchronized(this) {
            owner = key !in configured
            future = configured.getOrPut(key) { CompletableFuture() }
            if (owner) {
                owners[key] = thread
            } else {
                var dependency = owners[key]
                while (dependency != null) {
                    check(dependency !== thread) { "Circular module plugin dependency while loading $key" }
                    dependency = owners[waitingFor[dependency]]
                }
                waitingFor[thread] = key
            }
        }
        try {
            if (owner) {
                val module = getOrCreateModule(key)
                configure(module)
                future.complete(module)
                return module
            }
            return future.join()
        } catch (failure: Throwable) {
            if (owner) future.completeExceptionally(failure)
            throw failure
        } finally {
            synchronized(this) {
                if (owner) owners.remove(key) else waitingFor.remove(thread)
            }
        }
    }

    @Throws(YABuildException::class)
    open fun loadFromPaths(includeModules: MutableList<String>) {
        val modulesSpecLoader: ModulesSpecLoader = ParallelAllModulesSpecLoader(project)
        modulesSpecLoader.loadAllModules(includeModules)
        applyModulesModifications()
    }

    /**
     * Module may contain modifications. I.e. to other modules.
     */
    open fun applyModulesModifications() {
        allModules.values.forEach(Consumer { obj: Module? -> obj!!.applyExternalModifications() })
    }

    open fun getTask(taskPath: String): AbstractTask {
        val taskInstance = getTaskInstance(taskPath)
        val task = taskInstance.task
        requireNotNull(task) { "Task '" + taskInstance.taskName + "' doesn't exist!" }

        return task
    }

    open fun getTaskInstance(taskPath: String): TaskInstance {
        val graphTaskNode = TaskPathResolver.fromTaskPath(taskPath)
        val module = getOrCreateModule(graphTaskNode.modulePath!!)

        return module.getTaskInstance(graphTaskNode.taskName)
    }
}
