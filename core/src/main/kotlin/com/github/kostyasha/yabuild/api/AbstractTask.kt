package com.github.kostyasha.yabuild.api

import com.github.kostyasha.yabuild.api.AbstractTask.TaskArgBuilder
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.dsl.GroovySpec
import com.github.kostyasha.yabuild.dsl.ScriptActions
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.dsl.TaskDeclaration
import com.github.kostyasha.yabuild.dsl.TaskSpec
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.logging.BuildEvent.Progress
import com.github.kostyasha.yabuild.logging.logStream
import com.github.kostyasha.yabuild.utils.PathUtils
import com.github.kostyasha.yabuild.utils.ProductUtils
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InvalidClassException
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.ObjectStreamClass
import java.io.PrintStream
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Modifier
import java.util.ArrayList
import java.util.Arrays
import java.util.HashMap
import java.util.HashSet
import java.util.Locale
import javax.xml.parsers.ParserConfigurationException
import org.apache.commons.io.FileUtils
import org.apache.commons.lang3.ClassUtils
import org.apache.commons.lang3.reflect.FieldUtils
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.xml.sax.SAXException

/**
 * Class with a real task that should be configured with inputs and executed.
 */
@Extension
abstract class AbstractTask : TaskParent {
    internal var executionLoader: ClassLoader? = null
    internal var isolationId: String = IsolationMode.NONE.id

    internal var declaration: TaskDeclaration? = null
    private var printStream: PrintStream? = null

    private val childTasks: MutableMap<String, Int> = HashMap()

    //    public void setDepends(Set<Task> depends) {
    //        this.dependencies = depends;
    //    }
    @set:Synchronized
    open var otherProperties: MutableMap<String, Any?>? = null

    // ref to module which belong
    private var module: Module? = null

    // for task-in-task
    private var parent: TaskParent? = null

    open var description: String? = null
    open var group: String? = null

    /**
     * Name of the task defined in a task tree and dependencies.
     */
    open var taskName: String? = null

    private var result: TaskResult? = null

    @JvmField
    var previousState: TaskState? = null
    var currentState: TaskState? = null
    private var implementationClasses: MutableMap<String, String>? = null

    /**
     * User specified additional task classification.
     */
    @Input(required = false)
    @JvmField
    var id: String? = null

    /**
     * Resolved unique task id under TaskParent holder.
     */
    private var resolvedTaskId: String? = null

    @get:Synchronized
    open val taskId: String
        get() = resolvedTaskId ?: checkNotNull(getParent()).resolveTaskId(this, id).also { resolvedTaskId = it }

    open val depends: MutableSet<AbstractTask> = HashSet()

    open fun setModule(module: Module) {
        this.module = module
    }

    open fun getModule(): Module {
        return module!!
    }

    override fun getParent(): TaskParent? {
        if (parent == null) {
            return module
        }
        return parent
    }

    /**
     * Task's file system path.
     */
    override fun getPath(): String {
        return getParent()!!.dir(taskId).getPath()
    }

    /**
     * Task's cli full path i.e. '//module/module:taskName'.
     */
    override fun getFullPath(): String {
        // add tail for task-in-task
        if (this.isInTask) {
            if (id != null) {
                return getParent()!!.getFullPath() + ":[" + id + "]"
            }
            return getParent()!!.getFullPath() + ":[" + taskName + "]"
        }

        return getParent()!!.getFullPath() + ":" + taskName
    }

    /**
     * Each call will increase counters. Should be called before task's path calculation and execution.
     */
    @Synchronized
    override fun resolveTaskId(task: AbstractTask, id: String?): String {
        val baseName: String
        if (id == null) {
            baseName = task.taskName!!
        } else {
            baseName = task.taskName!! + "." + id
        }

        var i = childTasks.get(baseName)
        val num = if (i == null) 0 else ++i
        childTasks.put(baseName, num)

        return baseName + "." + String.format("%03d", num)
    }

    open val isInTask: Boolean
        /**
         * When we do task-in-task `callTask` call we want adjust log/path.
         */
        get() = parent != null && parent !== module

    /**
     * Dependency path.
     */
    open fun depends(vararg dependency: String?) {
        // only for DSL completion
        throw IllegalStateException("Don't call it")
    }

    open fun addDepends(vararg deps: AbstractTask?) {
        depends.addAll(Arrays.asList<AbstractTask>(*deps))
    }

    @Synchronized
    open fun clearOtherProperties() {
        otherProperties = null
    }

    @Throws(
        YABuildException::class,
        ParserConfigurationException::class,
        SAXException::class,
        IOException::class,
        ClassNotFoundException::class,
        InterruptedException::class
    )
    open fun run() {
        try {
            val ann = this.javaClass.getAnnotation<Task>(Task::class.java)
            if (ann == null) {
                throw YABuildException("Task is not marked with @Task annotation ")
            }
            if (!ann.incremental) {
                cleanTaskDir()
            }
            this.taskDir.mkdirs()
            doBuild()
            setResult(TaskResult.SUCCESS)
        } catch (t: Throwable) {
            setResult(TaskResult.FAIL)
            throw t
        }
    }

    /**
     * Here task processing happens.
     */
    @Throws(YABuildException::class, InterruptedException::class)
    abstract fun doBuild()

    /** Publish a cache hit, including the backing field of a DSL-generated getOutput().  */
    @Throws(IllegalAccessException::class)
    open fun reusePreviousOutput() {
        val output = FieldUtils.getField(javaClass, "output", true)
        if (output != null && output.isAnnotationPresent(Output::class.java)
            && !Modifier.isStatic(output.getModifiers()) && !Modifier.isFinal(output.getModifiers())
        ) {
            val saved = getPreviousState()!!.output
            if (ClassUtils.isAssignable(if (saved == null) null else saved.javaClass, output.getType())) {
                FieldUtils.writeField(output, this, saved, true)
            }
        }
        setResult(TaskResult.UPTODATE)
    }

    open fun setResult(result: TaskResult) {
        this.result = result
    }

    open fun cleanTaskDir() {
        log.debug("Cleaning task dir: {}", this.taskDir)
        FileUtils.deleteQuietly(this.taskDir)
        this.taskDir.mkdirs()
    }

    /**
     * Task's result after it's execution.
     */
    open fun getResult(): TaskResult? {
        return result
    }

    /**
     * Get directory under task's directory.
     */
    override fun dir(fileName: String): File {
        return file(fileName)
    }

    /**
     * Get file under task's directory.
     */
    override fun file(child: String): File {
        return File(this.taskDir, child)
    }

    open val taskDir: File
        get() {
            if (parent != null) {
                return parent!!.dir(taskId)
            }

            val moduleTmpDir =
                module!!.dir(Project.MODULE_TMPDIR)
            return File(moduleTmpDir, this.taskId)
        }

    /**
     * Print message into log output without new line.
     */
    override fun log(vararg obj: Any?) {
        getPrintStream().print(Project.joinLogParts(*obj))
    }

    override fun logln(vararg obj: Any?) {
        getPrintStream().println(Project.joinLogParts(*obj))
    }

    /** Replace this task's live status, or append a progress line in plain output.  */
    open fun progress(detail: String) {
        module!!.project.buildLogger.emit(Progress(getFullPath(), detail))
    }

    @Synchronized
    override fun getPrintStream(): PrintStream {
        if (printStream == null) printStream = logStream(module!!.project.buildLogger, getFullPath())
        return printStream!!
    }

    @Throws(IOException::class)
    open fun saveState(implementationClasses: MutableMap<String, String>?) {
        this.implementationClasses = implementationClasses
        try {
            saveState()
        } finally {
            this.implementationClasses = null
        }
    }

    /** Save the successful execution's inputs, output and implementation snapshot.  */
    @Throws(IOException::class)
    open fun saveState() {
        currentState = TaskState().also { it.isolationId = isolationId }

        val annotation = javaClass.getAnnotation<Task>(Task::class.java)
        if (annotation == null) {
            throw YABuildException("Task is not marked with @Task annotation ")
        }
        currentState!!.setTaskVersion(annotation.version)
        if (annotation.version == Task.AUTO_VERSION) {
            currentState!!.implementationStrategy = annotation.strategy.java.name
            currentState!!.implementationClasses = implementationClasses
        }

        val configuredInputs = taskName?.let { getModule().tasksPlugin.taskInstances[it]?.taskSpec?.getOtherProperties() }
        for (f in FieldUtils.getFieldsWithAnnotation(javaClass, Input::class.java)) {
            try {
                val input = f.getAnnotation<Input>(Input::class.java)
                if (!input.serializable) {
                    continue
                }

                val value = FieldUtils.readField(f, this, true)
                if (ScriptActions.supports(value)) {
                    // skip
                } else {
                    currentState!!.putInput(f.getName(), value)
                    if (value is ProductsProvider) {
                        val configured = configuredInputs?.get(f.name)
                        val tasks = when (configured) {
                            is TaskInstance -> listOf(configured)
                            is Collection<*> -> configured.filterIsInstance<TaskInstance>()
                            else -> emptyList()
                        }
                        if (tasks.isNotEmpty()) {
                            val paths = currentState!!.inputProductTasks ?: mutableMapOf<String, List<String>>()
                                .also { currentState!!.inputProductTasks = it }
                            paths[f.name] = tasks.map { it.fullPath }
                        }
                    }
                }
            } catch (e: IllegalAccessException) {
                throw IOException(e)
            }
        }

        currentState!!.putOutput(this.output)

        val taskFile = file(Project.TASK_STATE_FILE)
        FileUtils.createParentDirectories(taskFile)

        try {
            FileOutputStream(taskFile).use { f ->
                val paths = TaskStatePaths(getModule())
                object : ObjectOutputStream(f), TaskStatePaths.Stream {
                    override val statePaths = paths
                }.use { o ->
                    o.writeObject(currentState)
                    log.debug("Saved state {}", taskFile.getAbsolutePath())
                }
            }
        } catch (e: IOException) {
            log.error("failed to save file", e)
            FileUtils.delete(taskFile)
            throw e
        }
        previousState = null
    }

    /** Read the snapshot without changing the on-disk state. */
    @Throws(IOException::class)
    internal fun loadState(): TaskState? {
        val stateFile = file(Project.TASK_STATE_FILE)
        if (!stateFile.exists()) return null
        FileInputStream(stateFile).use { file ->
            val loader = executionLoader ?: javaClass.classLoader
            val paths = TaskStatePaths(getModule())
            val input = object : ObjectInputStream(file), TaskStatePaths.Stream {
                override val statePaths = paths

                override fun resolveClass(desc: ObjectStreamClass): Class<*> = try {
                    Class.forName(desc.name, false, loader)
                } catch (_: ClassNotFoundException) {
                    super.resolveClass(desc)
                }
            }
            input.use { return it.readObject() as TaskState? }
        }
    }

    open fun deleteState() {
        val stateFile = file(Project.TASK_STATE_FILE)
        if (stateFile.exists()) {
            log.debug("Deleting state file {}", stateFile.getAbsolutePath())
            FileUtils.deleteQuietly(stateFile)
        }
    }

    open fun getPreviousState(): TaskState? {
        if (previousState == null) {
            try {
                previousState = loadState()
            } catch (e: Exception) {
                when (e) {
                    is ClassNotFoundException, is InvalidClassException ->
                        log.debug("Ignoring incompatible task state for {}: {}", getFullPath(), e.message)
                    is IOException -> log.error("Failed load previous state", e)
                    else -> throw e
                }
                deleteState()
            }
        }
        return previousState
    }

    open fun setParent(taskInTask: TaskParent?) {
        this.parent = taskInTask
    }

    open fun callTask(taskClass: Class<out AbstractTask>): Any? {
        log.debug("Calling task-in-task {}", taskClass)
        return callTask(taskClass, null, null)
    }

    open fun callTask(
        input: MutableMap<String, Any?>,
        body: Any?
    ): Any? {
        val taskClass = (input["taskClass"] as Class<*>).asSubclass(AbstractTask::class.java)
        return callTask(taskClass, body)
    }

    /**
     * callTask(Task.class, arg: "value") is mapped to this.
     */
    open fun callTask(
        input: MutableMap<String, Any?>?,
        taskClass: Class<out AbstractTask>
    ): Any? {
        return callTask(taskClass, null, input)
    }

    open fun callTask(
        taskClass: Class<out AbstractTask>,
        input: MutableMap<String, Any?>?
    ): Any? {
        return callTask(taskClass, null, input)
    }

    open fun callTask(
        taskClass: Class<out AbstractTask>,
        taskArgBuilder: TaskArgBuilder
    ): Any? {
        return callTask(taskClass, null, taskArgBuilder.build())
    }

    @JvmOverloads
    open fun callTask(
        taskClass: Class<out AbstractTask>,
        body: Any?,
        properties: MutableMap<String, Any?>? = null
    ): Any? {
//        logln("Executing task-in-task: ", taskClass.getSimpleName());
        val ti = TaskInstance(module, taskClass)
        ti.taskName = taskClass.getSimpleName().lowercase(Locale.getDefault())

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

        //        final TaskSpec taskSpec = new TaskSpec(ti);
        if (properties != null) {
            taskSpec.getOtherProperties().putAll(properties)
        }
        //        taskSpec.setContextModule(module);
        if (body != null) {
            GroovySpec.bindClosure(taskSpec, body)
        }
        ti.taskSpec = taskSpec

        val task = ti.createTask()
        task.setParent(this)

        try {
            getModule().project.taskExecutor.execTask(task)
        } catch (e: YABuildException) {
            throw RuntimeException(e)
        } catch (e: InterruptedException) {
            throw RuntimeException(e)
        }

        return task.output
    }

    open val output: Any?
        /**
         * Find annotated output field.
         */
        get() {
            if (result == null) {
                // Ensure that task was run before returning result.
                throw RuntimeException("Can't get output, because task '" + taskName + "' wasn't run!")
            } else if (result == TaskResult.UPTODATE) {
                return getPreviousState()!!.output
            }

            for (f in FieldUtils.getFieldsWithAnnotation(
                javaClass,
                Output::class.java
            )) {
                try {
                    return FieldUtils.readField(f, this, true)
                } catch (e: IllegalAccessException) {
                    throw RuntimeException(e)
                }
            }
            log.debug(
                "no outputs in {}, returning null!",
                taskName
            )
            logln("Task output is empty, returning null.")
            return null
        }

    /**
     * Returns relative to `parent` string path.
     */
    protected open fun relativeToParent(someDir: File): String {
        return PathUtils.relativeToParent(this.taskDir, someDir)
    }

    open val isAlwaysRun: Boolean
        get() = false

    //    /**
    //     * PoC task call via methodMissing.
    //     * Result = ugly => delete it.
    //     */
    //    public Object methodMissing(String name, Object args) {
    //        Object[] objs = (Object[]) args;
    //        log.debug("method missing {}, args: {}", name, args);
    //        switch (name) {
    //            case "t_output_string":
    //                return callTask(OutputStringTask.class);
    //            case "t_print_input":
    //                return callTask(PrintInputTask.class, null, (Map) objs[0]);
    //            case "t_input_output_string":
    //                return callTask(InputOutputStringTask.class, null, (Map) objs[0]);
    //        }
    //        throw new RuntimeException("Method not found: " + name);
    //    }
    open class TaskArgBuilder {
        var args: MutableMap<String, Any?> = HashMap()
        var arg: String? = null

        constructor()

        constructor(arg: String?) {
            this.arg = arg
        }

        open fun input(key: String?, value: Any?): TaskArgBuilder {
            args.put(key!!, value)
            return this
        }

        /**
         * Don't add input if value is null.
         */
        open fun optInput(key: String?, value: Any?): TaskArgBuilder {
            if (value != null) args.put(key!!, value)
            return this
        }

        open fun field(argument: String?): TaskArgBuilder {
            arg = argument
            return this
        }

        @Throws(YABuildException::class)
        open fun value(value: Any?): TaskArgBuilder {
            if (arg == null) {
                throw YABuildException("Argument wasn't specified before!")
            }
            args.put(arg!!, value)
            arg = null
            return this
        }

        /**
         * If value null, then value would not be added.
         */
        @Throws(YABuildException::class)
        open fun optValue(value: Any?): TaskArgBuilder {
            if (arg == null) {
                throw YABuildException("Argument wasn't specified before!")
            }
            if (value != null) {
                args.put(arg!!, value)
            }
            arg = null
            return this
        }

        open fun build(): MutableMap<String, Any?> {
            return args
        }

        companion object {
            @JvmStatic
            fun taskArgs(): TaskArgBuilder {
                return TaskArgBuilder()
            }
        }
    }

    /**
     * @return all dependencies combined into List.
     */
    open fun taskDeps(): MutableList<Any?> {
        val objects = ArrayList<Any?>()

        for (task in this.depends) {
            val output = task.output
            if (output is MutableCollection<*>) {
                objects.addAll(output)
            } else {
                objects.add(output)
            }
        }

        return objects
    }

    companion object {
        private val log: Logger = LoggerFactory.getLogger(AbstractTask::class.java)
        @JvmStatic
        fun field(argument: String?): TaskArgBuilder {
            return TaskArgBuilder(argument)
        }

        @Throws(YABuildException::class)
        @JvmStatic
        fun expandProducts(vararg objects: Any?): MutableList<Product> {
            return ProductUtils.expand(*objects)
        }
    }
}
