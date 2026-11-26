package com.github.kostyasha.yabuild.api.module

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.IndentPrintStream
import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.TaskParent
import com.github.kostyasha.yabuild.api.TaskResult
import com.github.kostyasha.yabuild.api.action.ModifyAction
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.dsl.ModuleSpec
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin
import com.github.kostyasha.yabuild.plugins.module.ModulePluginInstance
import com.github.kostyasha.yabuild.plugins.module.TasksModulePlugin
import com.github.kostyasha.yabuild.utils.TaskPathResolver
import java.io.File
import java.io.PrintStream
import java.net.MalformedURLException
import java.net.URL
import java.util.ArrayList
import java.util.HashMap
import java.util.HashSet
import java.util.function.Consumer
import org.codehaus.plexus.classworlds.realm.ClassRealm
import org.codehaus.plexus.classworlds.realm.DuplicateRealmException
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * Module belong to Project and contains ModulePlugins.
 * One of hardcoded is "tasks" module plugin.
 * During DSL loading to this module may be contributed modifications.
 * I.e. task from other module modify task arguments in this module.
 * Such modifications should be applied after DSL files load and before dependency tree resolution.
 */
open class Module(
    private var name: String?, // project which module belong to.
    open val project: Project, open val moduleDir: File?
) : TaskParent {
    // contains initialised plugins
    open val plugins: MutableList<ModulePluginInstance> = ArrayList()

    private val modifyActions: MutableList<ModifyAction> = ArrayList()


    @JvmField
    var lineMapping: MutableMap<String, Int> = HashMap()

    private var moduleDescription: String? = null
    open val description: String? get() = moduleDescription

    // TODO from project root
    private val path: String? = null


    // virtual path from the root
    private var modulePath: String? = null

    // may be created but not filled with data
    open val realm: ClassRealm = try {
        project.classWorld.newRealm(name, Thread.currentThread().contextClassLoader)
    } catch (e: DuplicateRealmException) {
        throw YABuildException(e)
    }

    private val printStream = IndentPrintStream(project.printStream, LOG_INDENT)
    open val tasksPlugin = TasksModulePlugin("tasks", this, project.moduleRegistry)

    init {
        addPluginInstance(TasksModulePluginInstance("tasks", this, this.tasksPlugin))
    }

    @Synchronized
    open fun addPluginInstance(modulePluginInstance: ModulePluginInstance?) {
        plugins.add(modulePluginInstance!!)
    }

    /**
     * @return DSL object.
     */
    open fun initPlugin(args: MutableMap<String, Any?>): Any? {
        val id = args.get("name") as String?
        val taskName = args.get("task") as String?
        val modulePath = args.get("module") as String?
        val pluginId = args.get("pluginId")
        val pluginClass = args.get("pluginClass")
        val bindAs = args.get("bindAs") as String?

        val pluginInstance: ModulePluginInstance?

        if (modulePath != null) {
            logln("Loading module for plugin: ", modulePath)
            this.project.moduleRegistry.loadFromPaths(mutableListOf<String>(modulePath))
            logln("Building plugin module task: ", taskName)
            val module = this.project.moduleRegistry.getOrCreateModule("//" + modulePath)
            this.project.mGraph.fillModules(java.util.Map.of<String, Module>("//" + modulePath, module))
            val buildPlan = this.project.executeTask("//" + modulePath + ":" + taskName)
            val result = checkNotNull(buildPlan.lastTask.getResult())
            if (result.getOrdinal() < TaskResult.SUCCESS.getOrdinal()) {
                throw YABuildException("Failed to build plugin module task")
            }
            val output = buildPlan.lastTask.output
            val urls: MutableSet<URL> = HashSet()
            // todo migrate from URL
            try {
                if (output is ProductsProvider) {
                    for (p in output.get()) {
                        urls.add(p.srcFile.toURI().toURL())
                    }
                } else if (output is Product) {
                    urls.add(output.srcFile.toURI().toURL())
                }
            } catch (e: MalformedURLException) {
                throw YABuildException(e)
            }
            pluginInstance = ClassModulePluginInstance(bindAs, pluginId as String?, urls, this)
        } else if (pluginClass != null) {
            pluginInstance = ClassModulePluginInstance(bindAs, pluginClass as Class<*>, mutableSetOf<URL>(), this)
        } else {
            throw YABuildException("No plugin specified")
        }

        addPluginInstance(pluginInstance)

        return pluginInstance.DSL
    }

    open fun findModulePlugin(name: String): ModulePlugin? {
        for (ms in plugins) {
            if (name == ms.bindAs) {
                return ms.modulePlugin
            }
        }
        return null
    }

    open fun fillFromModuleSpec(moduleSpec: ModuleSpec) {
        if (moduleSpec.description != null) {
            moduleDescription = moduleSpec.description
        }
    }

    open fun getName(): String? {
        return name
    }

    override fun getPath(): String {
        if (modulePath == null) {
            return "//"
        }
        return TaskPathResolver.normalizeToAbsolutePath(modulePath!!)
    }

    override fun getFullPath(): String {
        return getPath()
    }

    @Synchronized
    override fun resolveTaskId(task: AbstractTask, id: String?): String {
        // task names are unique under Module
        if (id == null) {
            return task.taskName!!
        }
        return task.taskName + "." + id
    }

    open fun setName(name: String?) {
        log.debug("Setting name {}", name)
        this.name = name
    }

    open fun getTask(taskName: String?): AbstractTask? {
        val taskInstance = this.tasksPlugin.taskInstances.get(taskName)
        requireNotNull(taskInstance) { "Task '" + taskName + "' doesn't exist!" }

        return taskInstance.task
    }

    /**
     * Module internal modifications.
     */
    open fun applyLocalModifications() {
        this.tasksPlugin.applyModifications()
    }

    open fun applyExternalModifications() {
        modifyActions.forEach(Consumer { modifyAction: ModifyAction? -> modifyAction!!.apply(project) })
    }

    open fun addModifyAction(modifyAction: ModifyAction?) {
        modifyActions.add(modifyAction!!)
    }

    open fun initPlugin(modulePlugin: ModulePluginInstance?) {
        plugins.add(modulePlugin!!)
    }

    open fun getTaskInstance(taskName: String?): TaskInstance {
        return this.tasksPlugin.DSL.named(requireNotNull(taskName))
    }

    private fun expandTaskName(taskName: String?): String? {
        return taskName
    }

    private fun accept(action: ModifyAction) {
        action.apply(project)
    }

    open fun setPath(modulePath: String?) {
        this.modulePath = modulePath
    }

    override fun dir(child: String): File {
        return File(moduleDir, child)
    }

    override fun file(child: String): File {
        return File(moduleDir, child)
    }

    override fun getParent(): TaskParent {
        return this
    }

    override fun log(vararg objects: Any?) {
        project.log(LOG_INDENT)
        project.log(*objects)
    }

    override fun logln(vararg objects: Any?) {
        project.logln(*objects)
    }

    override fun getPrintStream(): PrintStream {
        return printStream
    }

    companion object {
        @JvmField
        val log: Logger = LoggerFactory.getLogger(Module::class.java)

        private const val LOG_INDENT = " "
    }
}
