package com.github.kostyasha.yabuild.dsl.kts

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.ModulesSpecLoader
import com.github.kostyasha.yabuild.dsl.ModuleSpec
import com.github.kostyasha.yabuild.dsl.TaskSpec
import com.github.kostyasha.yabuild.exceptions.YABuildException
import kotlin.script.experimental.jsr223.KotlinJsr223DefaultScriptEngineFactory
import java.io.File
import javax.script.SimpleBindings
import kotlin.reflect.KClass

object YabuildDsl {
    private val currentModule = ThreadLocal<ModuleDsl>()

    @JvmStatic
    fun runModuleScript(scriptFile: File, module: Module, modulesSpecLoader: ModulesSpecLoader): ModuleSpec {
        val engine = KotlinJsr223DefaultScriptEngineFactory().scriptEngine

        val moduleDsl = ModuleDsl(module, modulesSpecLoader)
        currentModule.set(moduleDsl)
        try {
            engine.eval(scriptFile.readText(), SimpleBindings())
            return moduleDsl.moduleSpec
        } catch (e: Exception) {
            throw YABuildException("Failed to load Kotlin module script '${scriptFile.absoluteFile}'", e)
        } finally {
            currentModule.remove()
        }
    }

    @JvmStatic
    fun module(action: ModuleDsl.() -> Unit) {
        val moduleDsl = currentModule.get()
            ?: throw IllegalStateException("module { } can only be called from a YABuild Kotlin module script")
        moduleDsl.action()
    }
}

class ModuleDsl internal constructor(
    private val module: Module,
    private val modulesSpecLoader: ModulesSpecLoader
) {
    internal val moduleSpec = ModuleSpec(module, modulesSpecLoader)

    var description: String?
        get() = moduleSpec.description
        set(value) {
            moduleSpec.description = value
        }

    fun include(path: String) {
        moduleSpec.include(path)
    }

    fun tasks(action: TasksDsl.() -> Unit) {
        TasksDsl(module).action()
    }
}

class TasksDsl internal constructor(private val module: Module) {
    fun <T : AbstractTask> register(
        name: String,
        taskClass: KClass<T>,
        action: TaskDsl.() -> Unit = {}
    ): TaskInstance {
        return register(name, taskClass.java, action)
    }

    fun <T : AbstractTask> register(
        name: String,
        taskClass: Class<T>,
        action: TaskDsl.() -> Unit = {}
    ): TaskInstance {
        val taskInstance = module.tasksPlugin.dsl.register(name, taskClass)
        val taskSpec = taskInstance.taskSpec
            ?: throw IllegalStateException("Task '$name' was registered without a TaskSpec")
        TaskDsl(module, taskSpec).action()
        taskSpec.postBind()
        return taskInstance
    }

    fun task(name: String): TaskInstance = module.tasksPlugin.dsl.named(name)
}

class TaskDsl internal constructor(
    private val module: Module,
    private val taskSpec: TaskSpec
) {
    var description: String?
        get() = taskSpec.description
        set(value) {
            taskSpec.description = value
        }

    var group: String?
        get() = taskSpec.group
        set(value) {
            taskSpec.group = value
        }

    fun depends(vararg dependencies: Any) {
        taskSpec.depends(*dependencies)
    }

    fun property(name: String, value: Any?) {
        taskSpec.propertyMissing(name, value)
    }

    fun task(name: String): TaskInstance = module.tasksPlugin.dsl.named(name)
}
