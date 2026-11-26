package com.github.kostyasha.yabuild.api.module

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.action.ModifyAction
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.utils.TaskPathResolver
import java.util.ArrayList
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer

/**
 * The place (in Project) where all modules are registered.
 */
open class ModuleRegistry(project: Project) {
    private val project: Project

    // module fullpath -> module object
    open val allModules: MutableMap<String, Module> = ConcurrentHashMap<String, Module>()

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
        var module = allModules.get(moduleFullPath)
        if (module == null) {
            val moduleName = TaskPathResolver.normalizeToAbsolutePath(moduleFullPath)
            module = Module(moduleName, project, project.file(moduleFullPath))
            //            module.setName(moduleName);
            module.setPath(moduleFullPath)
            allModules.put(moduleFullPath, module)
        }

        return module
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
