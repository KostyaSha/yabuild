package com.github.kostyasha.yabuild.dsl.kts

import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy
import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.ModulesSpecLoader
import com.github.kostyasha.yabuild.dsl.ProjectSpec
import com.github.kostyasha.yabuild.dsl.ServicesSpec
import com.github.kostyasha.yabuild.dsl.ModuleSpec
import com.github.kostyasha.yabuild.dsl.TaskDeclaration
import com.github.kostyasha.yabuild.dsl.TaskSpec
import com.github.kostyasha.yabuild.exceptions.YABuildException
import javax.script.ScriptEngineManager
import java.io.File
import javax.script.SimpleBindings
import kotlin.reflect.KClass

object YabuildDsl {
    private val scriptCaller = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
    private val currentModule = ThreadLocal<ModuleDsl>()

    private val currentProject = ThreadLocal<ProjectSpec>()

    internal fun runProjectScript(file: File) =
        evaluate(file, currentProject, ProjectSpec())

    @JvmStatic
    fun project(action: ProjectDsl.() -> Unit) {
        val model = checkNotNull(currentProject.get()) { "project { } requires a YABuild project script" }
        ProjectDsl(model).action()
    }

    @JvmStatic
    fun runModuleScript(scriptFile: File, module: Module, modulesSpecLoader: ModulesSpecLoader): ModuleSpec =
        evaluate(scriptFile, currentModule, ModuleDsl(module, modulesSpecLoader, scriptFile)).moduleSpec

    private fun <T> evaluate(file: File, scope: ThreadLocal<T>, model: T): T {
        val previous = scope.get()
        scope.set(model)
        try {
            val engine = checkNotNull(ScriptEngineManager().getEngineByExtension("kts")) {
                "Kotlin script engine is missing"
            }
            engine.eval(file.readText(), SimpleBindings())
            return model
        } catch (e: Exception) {
            throw YABuildException("Failed to load Kotlin configuration '${file.absolutePath}'", e)
        } finally {
            if (previous == null) scope.remove() else scope.set(previous)
        }
    }

    @JvmStatic
    fun module(action: ModuleDsl.() -> Unit) {
        val moduleDsl = currentModule.get()
            ?: throw IllegalStateException("module { } can only be called from a YABuild Kotlin module script")
        TaskDeclaration.inScript(moduleDsl.scriptFile, scriptCaller.callerClass) { moduleDsl.action() }
    }
}

class ProjectDsl internal constructor(private val model: ProjectSpec) {
    var isolation: ClassLoadingPolicy?
        get() = model.isolation
        set(value) { model.isolation = value }

    var debug: Boolean
        get() = model.getDebug() ?: true
        set(value) = model.setDebug(value)

    fun includeModule(path: String) = model.includeModule(path)

    fun services(action: ServicesSpec.() -> Unit) = ServicesSpec(model).action()
}

class ModuleDsl internal constructor(
    private val module: Module,
    private val modulesSpecLoader: ModulesSpecLoader,
    internal val scriptFile: File
) {
    var isolation: ClassLoadingPolicy?
        get() = moduleSpec.isolation
        set(value) { moduleSpec.isolation = value }

    internal val moduleSpec = ModuleSpec(module, modulesSpecLoader)

    var description: String?
        get() = moduleSpec.description
        set(value) {
            moduleSpec.description = value
        }

    val plugins get() = moduleSpec.plugins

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
        return configure(module.tasksPlugin.DSL.register(name, taskClass), action)
    }

    fun registerFromJar(
        name: String, producer: String, className: String, action: TaskDsl.() -> Unit = {}
    ): TaskInstance = configure(module.tasksPlugin.DSL.registerFromJar(name, producer, className), action)

    private fun configure(taskInstance: TaskInstance, action: TaskDsl.() -> Unit): TaskInstance {
        val taskSpec = taskInstance.taskSpec
            ?: throw IllegalStateException("Task '${taskInstance.taskName}' was registered without a TaskSpec")
        TaskDsl(module, taskSpec).action()
        taskSpec.postBind()
        return taskInstance
    }

    fun task(name: String): TaskInstance = module.tasksPlugin.DSL.named(name)
}

class TaskDsl internal constructor(
    private val module: Module,
    private val taskSpec: TaskSpec
) {
    var isolation: ClassLoadingPolicy?
        get() = taskSpec.isolation
        set(value) { taskSpec.isolation = value }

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

    fun task(name: String): TaskInstance = module.tasksPlugin.DSL.named(name)
}
