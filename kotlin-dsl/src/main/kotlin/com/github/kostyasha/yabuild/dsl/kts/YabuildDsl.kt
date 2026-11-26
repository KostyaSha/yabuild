package com.github.kostyasha.yabuild.dsl.kts

import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy
import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.ModulesSpecLoader
import com.github.kostyasha.yabuild.dsl.ProjectSpec
import com.github.kostyasha.yabuild.dsl.ServicesSpec
import com.github.kostyasha.yabuild.dsl.SourceScopesSpec
import com.github.kostyasha.yabuild.dsl.ModuleSpec
import com.github.kostyasha.yabuild.dsl.TaskDeclaration
import com.github.kostyasha.yabuild.dsl.TaskSpec
import com.github.kostyasha.yabuild.exceptions.YABuildException
import javax.script.ScriptEngineManager
import java.io.File
import javax.script.SimpleBindings
import kotlin.reflect.KClass
import kotlin.reflect.KMutableProperty1
import kotlin.script.experimental.api.ResultValue
import kotlin.script.experimental.api.ScriptCompilationConfiguration
import kotlin.script.experimental.api.ScriptDiagnostic
import kotlin.script.experimental.api.ScriptEvaluationConfiguration
import kotlin.script.experimental.api.implicitReceivers
import kotlin.script.experimental.api.valueOr
import kotlin.script.experimental.host.FileScriptSource
import kotlin.script.experimental.jvm.baseClassLoader
import kotlin.script.experimental.jvm.dependenciesFromClassloader
import kotlin.script.experimental.jvm.jvm
import kotlin.script.experimental.jvmhost.BasicJvmScriptingHost
import org.apache.commons.lang3.reflect.FieldUtils

private val scriptCaller = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)

object YabuildDsl {
    private val currentModule = ThreadLocal<ModuleDsl>()

    private val currentProject = ThreadLocal<ProjectSpec>()

    internal fun runProjectScript(file: File) =
        evaluate(file, currentProject, ProjectSpec()) {
            val engine = checkNotNull(ScriptEngineManager().getEngineByExtension("kts")) {
                "Kotlin script engine is missing"
            }
            engine.eval(file.readText(), SimpleBindings())
        }

    @JvmStatic
    fun project(action: ProjectDsl.() -> Unit) {
        val model = checkNotNull(currentProject.get()) { "project { } requires a YABuild project script" }
        ProjectDsl(model).action()
    }

    @JvmStatic
    fun runModuleScript(scriptFile: File, module: Module, modulesSpecLoader: ModulesSpecLoader): ModuleSpec =
        evaluate(scriptFile, currentModule, ModuleDsl(module, modulesSpecLoader, scriptFile)) { moduleDsl ->
            val classLoader = Thread.currentThread().contextClassLoader
            val compilation = ScriptCompilationConfiguration {
                implicitReceivers(ModuleDsl::class)
                jvm { dependenciesFromClassloader(classLoader = classLoader, wholeClasspath = true, unpackJarCollections = true) }
            }
            val evaluation = ScriptEvaluationConfiguration {
                implicitReceivers(moduleDsl)
                jvm { baseClassLoader(classLoader) }
            }
            val result = BasicJvmScriptingHost().eval(FileScriptSource(scriptFile), compilation, evaluation).valueOr { failure ->
                val errors = failure.reports.filter { it.severity >= ScriptDiagnostic.Severity.ERROR }
                throw YABuildException(errors.joinToString("\n") { it.render() }, errors.firstNotNullOfOrNull { it.exception })
            }
            val value = result.returnValue
            if (value is ResultValue.Error) throw value.error
        }.moduleSpec

    private fun <T> evaluate(file: File, scope: ThreadLocal<T>, model: T, run: (T) -> Unit): T {
        val previous = scope.get()
        scope.set(model)
        try {
            run(model)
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

    fun sourceScopes(configure: SourceScopesSpec.() -> Unit) {
        moduleSpec.sourceScopes(configure)
    }

    fun include(path: String) {
        moduleSpec.include(path)
    }

    fun tasks(action: TasksDsl.() -> Unit) {
        TaskDeclaration.inScript(scriptFile, scriptCaller.callerClass) { TasksDsl(module).action() }
    }
}

class TasksDsl internal constructor(private val module: Module) {
    fun <T : AbstractTask> register(
        name: String,
        taskClass: KClass<T>,
        action: TypedTaskDsl<T>.() -> Unit = {}
    ): TaskInstance {
        return register(name, taskClass.java, action)
    }

    fun <T : AbstractTask> register(
        name: String,
        taskClass: Class<T>,
        action: TypedTaskDsl<T>.() -> Unit = {}
    ): TaskInstance {
        return configure(module.tasksPlugin.DSL.register(name, taskClass)) { spec ->
            TypedTaskDsl(module, spec, taskClass).action()
        }
    }

    /** Configure a task through the specification declared by its @Task annotation. */
    fun <T : AbstractTask, S : TaskSpec> register(
        name: String,
        taskClass: KClass<T>,
        specClass: KClass<S>,
        action: S.() -> Unit
    ): TaskInstance = configure(module.tasksPlugin.DSL.register(name, taskClass.java)) { spec ->
        require(specClass.java.isInstance(spec)) {
            "Task '$name' has specification ${spec.javaClass.name}, expected ${specClass.java.name}"
        }
        specClass.java.cast(spec).action()
    }

    fun registerFromJar(
        name: String, producer: String, className: String, action: TaskDsl.() -> Unit = {}
    ): TaskInstance = configure(module.tasksPlugin.DSL.registerFromJar(name, producer, className)) { spec ->
        TaskDsl(module, spec).action()
    }

    fun registerFromJar(
        name: String, producer: String, className: String,
        inputs: Map<String, Any>, action: TaskDsl.() -> Unit = {}
    ): TaskInstance = registerFromJar(name, producer, className) {
        inputs.forEach { (name, value) -> property(name, value) }
        action()
    }

    private fun configure(taskInstance: TaskInstance, action: (TaskSpec) -> Unit): TaskInstance {
        val taskSpec = taskInstance.taskSpec
            ?: throw IllegalStateException("Task '${taskInstance.taskName}' was registered without a TaskSpec")
        action(taskSpec)
        taskSpec.postBind()
        return taskInstance
    }

    fun task(name: String): TaskInstance = module.tasksPlugin.DSL.named(name)
}

open class TaskDsl internal constructor(
    private val module: Module,
    private val taskSpec: TaskSpec
) {
    fun file(path: String): File = module.file(path)

    fun dir(path: String) = taskSpec.dir(path)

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

    /** Sets an input by name when the task implementation is loaded from a JAR. */
    infix fun String.setTo(value: Any) {
        property(this, value)
    }

    fun task(name: String): TaskInstance = module.tasksPlugin.DSL.named(name)
}

class TypedTaskDsl<T : AbstractTask> internal constructor(
    module: Module,
    taskSpec: TaskSpec,
    private val taskClass: Class<T>
) : TaskDsl(module, taskSpec) {
    /** Records a typed input on the task spec for binding when the task executes. */
    infix fun <V> KMutableProperty1<in T, V>.setTo(value: V & Any) {
        require(FieldUtils.getField(taskClass, name, true)?.isAnnotationPresent(Input::class.java) == true) {
            "'$name' is not an @Input field on ${taskClass.name}"
        }
        property(name, value)
    }
}
