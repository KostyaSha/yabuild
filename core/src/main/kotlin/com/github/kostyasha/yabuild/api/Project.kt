package com.github.kostyasha.yabuild.api

import com.github.kostyasha.yabuild.api.io.InputProvider
import com.github.kostyasha.yabuild.api.io.OutputProvider
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.field.FieldsInitializer
import com.github.kostyasha.yabuild.api.io.field.FieldsProcessor
import com.github.kostyasha.yabuild.api.io.field.SequentialFieldsInitializer
import com.github.kostyasha.yabuild.api.io.field.SequientialFieldsProcessor
import com.github.kostyasha.yabuild.api.io.field.change.AnnotationEqualsFieldChange
import com.github.kostyasha.yabuild.api.io.field.change.BooleanFieldChange
import com.github.kostyasha.yabuild.api.io.field.change.ClosureFieldChange
import com.github.kostyasha.yabuild.api.io.field.change.DirectoryProviderFieldChange
import com.github.kostyasha.yabuild.api.io.field.change.FieldChange
import com.github.kostyasha.yabuild.api.io.field.change.IncrementalProductsProviderFieldChange
import com.github.kostyasha.yabuild.api.io.field.change.ListFieldChange
import com.github.kostyasha.yabuild.api.io.field.change.MapFieldChange
import com.github.kostyasha.yabuild.api.io.field.change.ProductsProviderFieldChange
import com.github.kostyasha.yabuild.api.io.field.change.StringField
import com.github.kostyasha.yabuild.api.io.field.change.StringProviderFieldChange
import com.github.kostyasha.yabuild.api.io.field.transform.DirectoryBuilderToDirectoryProvider
import com.github.kostyasha.yabuild.api.io.field.transform.FieldTransform
import com.github.kostyasha.yabuild.api.io.field.transform.IncrementalProductsProviderToProductsProvider
import com.github.kostyasha.yabuild.api.io.field.transform.IntegerToStringTransform
import com.github.kostyasha.yabuild.api.io.field.transform.ListStringToStringsProviderTransform
import com.github.kostyasha.yabuild.api.io.field.transform.ListToIncrementalProductsProviderTransform
import com.github.kostyasha.yabuild.api.io.field.transform.ListToProductsProviderTransform
import com.github.kostyasha.yabuild.api.io.field.transform.ProductBuilderToIncrementalProductsProvider
import com.github.kostyasha.yabuild.api.io.field.transform.ProductProviderToListFieldTransform
import com.github.kostyasha.yabuild.api.io.field.transform.ProductsBuilderToProductsProvider
import com.github.kostyasha.yabuild.api.io.field.transform.ProductsProviderToIncrementalProductsProvider
import com.github.kostyasha.yabuild.api.io.field.transform.SetToProductsProviderTransform
import com.github.kostyasha.yabuild.api.io.field.transform.StringProviderToStringTransform
import com.github.kostyasha.yabuild.api.io.field.transform.StringToStringProviderTransform
import com.github.kostyasha.yabuild.api.io.field.transform.StringToStringsProviderTransform
import com.github.kostyasha.yabuild.api.io.field.transform.TaskInstanceToObjectTransform
import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy
import com.github.kostyasha.yabuild.api.isolation.ClassLoadingRequest
import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.api.isolation.withContextLoader
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.ModuleRegistry
import com.github.kostyasha.yabuild.build.BuildPlan
import com.github.kostyasha.yabuild.build.BuildPlanExecutor
import com.github.kostyasha.yabuild.build.BuiltClasspaths
import com.github.kostyasha.yabuild.build.DefaultTaskExecutor
import com.github.kostyasha.yabuild.build.SequentialBuildPlanExecutor
import com.github.kostyasha.yabuild.dsl.ConfigurationLanguages
import com.github.kostyasha.yabuild.dsl.ProjectSpec
import com.github.kostyasha.yabuild.dsl.ScriptBytecode
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.graph.GraphTaskEdge
import com.github.kostyasha.yabuild.graph.GraphTaskNode
import com.github.kostyasha.yabuild.graph.TasksGraph
import com.github.kostyasha.yabuild.logging.BuildLogger
import com.github.kostyasha.yabuild.logging.ConsoleBuildLogger
import com.github.kostyasha.yabuild.logging.logStream
import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin
import com.github.kostyasha.yabuild.tasks.ScriptedTask
import com.github.kostyasha.yabuild.utils.ExtensionFinder
import com.github.kostyasha.yabuild.utils.TaskPathResolver
import java.io.File
import java.io.IOException
import java.io.OutputStreamWriter
import java.io.PrintStream
import java.lang.reflect.InvocationTargetException
import java.net.URL
import java.net.URLClassLoader
import java.nio.charset.StandardCharsets
import java.util.ArrayList
import java.util.Arrays
import java.util.HashSet
import java.util.Objects
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer
import org.codehaus.plexus.classworlds.ClassWorld
import org.jgrapht.Graph
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * The heart of all project handling.
 * Project contains `Modules`.
 *
 * 1) Load all files into Specs.
 * 2) fill graph with requested (all) tasks info
 * 3) calculate task dependencies into build order.
 * 4) build buildplan
 */
open class Project @JvmOverloads constructor(
    open val projectDir: File,
    open val buildLogger: BuildLogger = ConsoleBuildLogger(
        OutputStreamWriter(
            System.out, StandardCharsets.UTF_8
        ), false
    )
) : AutoCloseable {
    private var enclosingBuild: Project? = null
    private val includedProjects = mutableListOf<Project>()
    var rootModulePath: String = "//"
        private set
    val buildRootDirectory: File get() = enclosingBuild?.projectDir ?: projectDir

    internal fun qualifyModulePath(path: String): String {
        val relative = path.removePrefix("//")
        if (relative.isEmpty()) return rootModulePath
        val separator = if (rootModulePath == "//") "" else "/"
        return rootModulePath + separator + relative
    }

    val baseClassLoader: ClassLoader = Thread.currentThread().contextClassLoader ?: Project::class.java.classLoader
    internal var configuredIsolation: ClassLoadingPolicy? = null
        private set
    var isolation: ClassLoadingPolicy
        get() = configuredIsolation ?: IsolationMode.NONE
        set(value) { configuredIsolation = value }
    private val ownedLoaders = mutableListOf<URLClassLoader>()

    @Synchronized
    internal fun ownLoader(loader: URLClassLoader): ClassLoader {
        ownedLoaders.add(loader)
        return loader
    }

    @Synchronized
    override fun close() {
        try {
            includedProjects.asReversed().forEach { it.close() }
            ownedLoaders.asReversed().forEach { it.close() }
        } finally {
            classWorld.close()
        }
    }

    /** Resolve a registered class or an entry point supplied by a module build. */
    @JvmOverloads
    fun implementationLoader(
        policy: ClassLoadingPolicy, module: Module?, name: String,
        type: Class<*>? = null, urls: List<URL> = emptyList()
    ): ClassLoader {
        val parent = type?.classLoader ?: module?.realm ?: baseClassLoader
        if (policy === IsolationMode.NONE && urls.isEmpty()) return parent
        val classpath = buildList {
            addAll(urls)
            type?.protectionDomain?.codeSource?.location?.let(::add)
            if (type != null && parent is URLClassLoader && parent !== baseClassLoader) addAll(parent.urLs)
        }.distinct()
        val sharedTypes = type?.getAnnotation(Task::class.java)?.sharedTypes.orEmpty().map { it.java.name }.toSet()
        val inMemory = type != null && type.protectionDomain?.codeSource?.location == null
        return policy.loader(ClassLoadingRequest(this, module, name, parent, classpath, urls, sharedTypes, inMemory))
    }

    private val localBuiltClasspaths = BuiltClasspaths(this)
    internal val builtClasspaths: BuiltClasspaths get() = enclosingBuild?.builtClasspaths ?: localBuiltClasspaths

    open val classWorld: ClassWorld = ClassWorld()

    open val printStream: PrintStream = logStream(buildLogger, null)

    open val mGraph: TasksGraph = TasksGraph()

    //    Map<String, ProjectService> namedServices = new ConcurrentHashMap<>();
    var plugins: MutableList<ProjectPlugin> = ArrayList()


    open var isDebug: Boolean = true

    open val scriptBytecode: ScriptBytecode = ScriptBytecode()
    open val configurationLanguages: ConfigurationLanguages = ConfigurationLanguages()

    // classes that can be inputed from DSL script
    val inputClasses: MutableList<Class<*>> = Arrays.asList<Class<*>>(
        Boolean::class.java,
        String::class.java,
        TaskInstance::class.java,
        InputProvider::class.java,

        MutableMap::class.java,
        MutableList::class.java,  //            IsolationMode.class,
        Product::class.java
    )

    // classes that allowed in Task java object
    val inputResultedClasses: MutableList<Class<*>> = Arrays.asList<Class<*>>(
        Boolean::class.java,
        String::class.java,
        InputProvider::class.java,

        MutableMap::class.java,
        MutableList::class.java //            IsolationMode.class
    )

    // Transform 'inputClasses' into 'inputResultedClasses'
    // TODO rework
    val transformers: MutableList<FieldTransform<*>> = Arrays.asList<FieldTransform<*>>(
        IntegerToStringTransform(),
        StringToStringsProviderTransform(),
        ListStringToStringsProviderTransform(),
        DirectoryBuilderToDirectoryProvider(),
        IncrementalProductsProviderToProductsProvider(),
        ListToIncrementalProductsProviderTransform(),
        ListToProductsProviderTransform(),
        SetToProductsProviderTransform(),
        ProductBuilderToIncrementalProductsProvider(),
        ProductsBuilderToProductsProvider(),
        ProductProviderToListFieldTransform(),
        ProductsProviderToIncrementalProductsProvider(),
        StringProviderToStringTransform(),
        StringToStringProviderTransform(),
        TaskInstanceToObjectTransform()
    )

    val outputClasses: MutableList<Class<*>> = Arrays.asList<Class<*>>(
        String::class.java,
        OutputProvider::class.java,
        Product::class.java
    )

    @JvmField
    val preimportedTasks: MutableSet<Class<out AbstractTask>>
    open val isCacheable: Boolean = false

    init {
        val tmpDir = File(".yabuild/internal/tmpdir")
        tmpDir.mkdirs()
        System.setProperty("java.io.tmpdir", tmpDir.getAbsolutePath())
        System.setProperty("java.awt.headless", "true")
    }

    val projectFileSystem = ProjectFileSystem(projectDir)
    private val localModuleRegistry = ModuleRegistry(this)
    open val moduleRegistry: ModuleRegistry get() = enclosingBuild?.moduleRegistry ?: localModuleRegistry

    init {
        initTaskFieldChanges()
        preimportedTasks = getPreimportedTasks()
    }

    open val fieldsProcessor: FieldsProcessor = SequientialFieldsProcessor(taskFieldChanges)
    open val fieldsInitializer: FieldsInitializer = SequentialFieldsInitializer(inputClasses, inputResultedClasses, transformers)
    open val taskExecutor = DefaultTaskExecutor(fieldsProcessor)
    private var buildPlanExecutor: BuildPlanExecutor = SequentialBuildPlanExecutor(taskExecutor)

    private fun initTaskFieldChanges() {
        taskFieldChanges.addAll(FIELD_CHANGES)
        for (fieldChange in ExtensionFinder.findExtensions<FieldChange>(FieldChange::class.java)) {
            try {
                taskFieldChanges.add(fieldChange.getDeclaredConstructor().newInstance())
            } catch (e: InstantiationException) {
                throw YABuildException(e)
            } catch (e: InvocationTargetException) {
                throw YABuildException(e)
            } catch (e: NoSuchMethodException) {
                throw YABuildException(e)
            } catch (e: IllegalAccessException) {
                throw YABuildException(e)
            }
        }
    }

    open fun getPreimportedTasks(): MutableSet<Class<out AbstractTask>> {
        return ExtensionFinder.findExtensions<AbstractTask>(AbstractTask::class.java)
    }

    @Throws(YABuildException::class)
    open fun registerNamedService(name: String?, serviceClass: Class<out ProjectPlugin>) {
        registerNamedService(name, serviceClass, isolation)
    }

    open fun registerNamedService(name: String?, serviceClass: Class<out ProjectPlugin>, policy: ClassLoadingPolicy) {
        val loader = implementationLoader(policy, null, serviceClass.name, serviceClass)
        withContextLoader(loader) {
            try {
                val type = loader.loadClass(serviceClass.name).asSubclass(ProjectPlugin::class.java)
                val plugin = type.getConstructor(Project::class.java).newInstance(this)
                plugin.executionLoader = loader
                if (name != null) plugin.setName(name)
                plugins.add(plugin)
            } catch (e: ReflectiveOperationException) {
                throw YABuildException("Cannot create project plugin ${serviceClass.name}", e)
            }
        }
    }

    /**
     * Project plugins can add things to Modules.
     */
    open fun pluginsApply(module: Module?) {
        plugins.forEach { plugin -> withContextLoader(plugin.executionLoader) { plugin.apply(module) } }
    }

    open fun startAllTasks(): BuildPlan {
        return executeTasksAll()
    }

    open fun startTask(taskPath: String?): BuildPlan {
        return executeTask(taskPath)
    }

    open fun executeTask(taskPath: String?): BuildPlan {
        return executePlan(createBuildPlan(taskPath))
    }

    private fun executeTasksAll(): BuildPlan {
        return executePlan(createBuildPlan(null))
    }

    internal fun executePlan(buildPlan: BuildPlan): BuildPlan {
        val participants = (listOf(this) + buildPlan.buildOrder.map { it.getModule().project }).distinct()
        val listeners = participants.flatMap { it.plugins.toList() }
        listeners.forEach { it.notifyBuild { buildStarted(buildPlan) } }
        var failure: Throwable? = null
        try {
            buildPlanExecutor.execute(buildPlan)
        } catch (error: Throwable) {
            failure = error
            buildPlan.result = TaskResult.FAIL
            throw error
        } finally {
            listeners.asReversed().forEach { it.notifyBuild { buildFinished(buildPlan, failure) } }
        }
        logln("Total execution time: ", buildPlan.totalTime.toString(), " ms")
        return buildPlan
    }

    private fun ProjectPlugin.notifyBuild(callback: ProjectPlugin.() -> Unit) {
        try {
            withContextLoader(executionLoader) { callback() }
        } catch (error: Exception) {
            log?.warn("Build lifecycle callback failed in ${javaClass.name}", error)
        }
    }

    open fun createBuildPlan(taskPath: String?): BuildPlan {
        val graphTaskNode = if (taskPath == null) null else TaskPathResolver.fromTaskPath(taskPath)
        return planForGraph(mGraph.getSubGraphForTask(graphTaskNode))
    }

    internal fun planForGraph(subGraphForTask: Graph<GraphTaskNode, GraphTaskEdge>): BuildPlan {
        val buildOrder: ArrayList<GraphTaskNode> = TasksGraph.generateBuildOrder(subGraphForTask)
        if (this.isDebug) {
            TasksGraph.printBuildOrder(buildOrder, printStream)
        }
        // wire dependencies in task instances
        buildOrder.forEach(Consumer { node: GraphTaskNode? ->
            val taskInstance = moduleRegistry.getTaskInstance(node!!.fullPath)
            subGraphForTask.outgoingEdgesOf(node).forEach(Consumer { edge: GraphTaskEdge? ->
                val n = edge!!.taskDescriptorTarget
                taskInstance.adddepends(moduleRegistry.getTaskInstance(n!!.fullPath))
            })
        })
        // create Task's from TaskInstance's
        val tasks = buildOrder.stream()
            .map<AbstractTask> { node: GraphTaskNode? -> moduleRegistry.getTask(node!!.fullPath) }
            .toList()

        val buildPlan = BuildPlan(subGraphForTask, tasks)
        return buildPlan
    }

    open fun createBuildPlanFromTasks(taskPath: String?): BuildPlan {
        val graphTaskNode = if (taskPath == null) null else TaskPathResolver.fromTaskPath(taskPath)
        val subGraphForTask: Graph<GraphTaskNode, GraphTaskEdge> = mGraph.getSubGraphForTask(graphTaskNode)

        val buildOrder: ArrayList<GraphTaskNode> = TasksGraph.generateBuildOrder(subGraphForTask)
        if (this.isDebug) {
            TasksGraph.printBuildOrder(buildOrder, printStream)
        }
        // wire dependencies in task instances
        buildOrder.forEach(Consumer { node: GraphTaskNode? ->
            val task = moduleRegistry.getTask(node!!.fullPath)
            subGraphForTask.outgoingEdgesOf(node).forEach(Consumer { edge: GraphTaskEdge? ->
                val n = edge!!.taskDescriptorTarget
                task.addDepends(moduleRegistry.getTask(n!!.fullPath))
            })
        })
        // create Task's from TaskInstance's
        val tasks = buildOrder.stream()
            .map<AbstractTask> { node: GraphTaskNode? -> moduleRegistry.getTask(node!!.fullPath) }
            .toList()

        val buildPlan = BuildPlan(subGraphForTask, tasks)
        return buildPlan
    }

    @Throws(IOException::class)
    open fun loadRequired() {
    }

    /**
     * Read project config, load it's module's specs.
     * May not be called if we create Modules programmatically.
     */
    @Throws(YABuildException::class)
    open fun loadProject() {
        val configurations = linkedMapOf<Project, ProjectSpec>()
        val directories = mutableSetOf<File>()
        val modulesByDirectory = mutableMapOf<File, Project>()
        val modulePaths = linkedSetOf<String>()
        collectConfiguration(configurations, directories, modulePaths, modulesByDirectory)
        configurations.forEach { (project, spec) -> project.configureProject(spec) }
        moduleRegistry.loadFromPaths(modulePaths.toMutableList())
        mGraph.fillModules(moduleRegistry.allModules)
    }

    private fun collectConfiguration(
        configurations: MutableMap<Project, ProjectSpec>,
        directories: MutableSet<File>,
        modulePaths: MutableSet<String>,
        modulesByDirectory: MutableMap<File, Project>
    ) {
        if (!directories.add(projectDir.canonicalFile)) {
            throw YABuildException("Project directory is included more than once: $projectDir")
        }
        val projectFile = configurationLanguages.find(projectDir, "yabuild_project")
        val moduleFile = configurationLanguages.find(projectDir, "yabuild_module")
        if (enclosingBuild != null && projectFile == null && moduleFile == null) {
            throw YABuildException("No project or module configuration in included project $projectDir")
        }
        val spec = projectFile?.let { parseProject(it, isCacheable) } ?: ProjectSpec()
        configurations[this] = spec
        val localModules = spec.includeModules.map(TaskPathResolver::normalizeToAbsolutePath).toMutableSet()
        if (moduleFile != null) localModules.add("//")
        for (localPath in localModules) {
            val path = qualifyModulePath(localPath)
            if (!modulePaths.add(path)) {
                throw YABuildException("Module '$path' is declared by more than one project")
            }
            val directory = dir(localPath.removePrefix("//")).canonicalFile
            val previousOwner = modulesByDirectory.putIfAbsent(directory, this)
            if (previousOwner != null && previousOwner !== this) {
                throw YABuildException("Module directory '$directory' belongs to more than one included project")
            }
            if (enclosingBuild != null) moduleRegistry.setModuleProject(path, this)
        }

        for ((directory, name) in spec.includedProjects) {
            val path = qualifyModulePath("//$name")
            if (localModules.any { it == "//$name" || it.startsWith("//$name/") }) {
                throw YABuildException("Included project '$path' conflicts with a module")
            }
            val root = File(directory).let { if (it.isAbsolute) it else dir(directory) }.absoluteFile.normalize()
            val included = Project(root, buildLogger)
            included.enclosingBuild = enclosingBuild ?: this
            included.rootModulePath = path
            includedProjects.add(included)
            moduleRegistry.setModuleProject(path, included)
            included.collectConfiguration(configurations, directories, modulePaths, modulesByDirectory)
        }
    }

    private fun configureProject(projectSpec: ProjectSpec) {
        if (projectSpec.getDebug() != null) {
            this.isDebug = projectSpec.getDebug()!!
        }

        projectSpec.isolation?.let { isolation = it }
        for (entry in projectSpec.serviceEntries) {
            val clazz = entry.clazz
            val named = entry.named
            val policy = entry.isolation
            if (policy == null) registerNamedService(named, requireNotNull(clazz))
            else registerNamedService(named, requireNotNull(clazz), policy)
        }
    }

    /**
     * Bind project file to ProjectSpec object.
     */
    @Throws(YABuildException::class)
    open fun parseProject(projectPath: File, cacheable: Boolean): ProjectSpec {
        return configurationLanguages.reader(projectPath).project(projectPath, this, cacheable)
    }

    open fun file(child: String): File {
        return File(projectDir, child)
    }

    open fun dir(child: String): File {
        return File(projectDir, child)
    }

    open fun logln(vararg objects: Any?) {
        printStream.println(joinLogParts(*objects))
    }

    open fun log(vararg objects: Any?) {
        printStream.print(joinLogParts(*objects))
    }

    open fun getBuildPlanExecutor(): BuildPlanExecutor {
        return buildPlanExecutor
    }

    open fun setBuildPlanExecutor(executor: BuildPlanExecutor) {
        buildPlanExecutor = Objects.requireNonNull<BuildPlanExecutor>(executor)
    }

    companion object {
        @JvmField
        val log: Logger? = LoggerFactory.getLogger(Project::class.java)

        const val PROJECT_FILE: String = "yabuild_project.groovy"
        const val MODULE_FILE: String = "yabuild_module.groovy"
        const val KOTLIN_MODULE_FILE: String = "yabuild_module.kts"

        const val PROJECT_TMPDIR: String = ".prjyabuild"
        const val MODULE_TMPDIR: String = ".yabuild"
        const val TASK_STATE_FILE: String = ".state.bin"
        const val CONFIG_DIR_HOME: String = ".yabuild"

        //    // pre-imports into DSL script
        //    public final static List<Class<>> PREIMPORTED = asList(
        //            JavacTask.class,
        //            JavaBinaryTask.class,
        //            JavaLibraryTask.class,
        //            JarTask.class,
        //            TextTask.class,
        //            EmptyTask.class,
        //            HelloWorldTask.class,
        //            OutputStringTask.class,
        //            PrintInputTask.class,
        //            ScriptedTask.class,
        //            ZipTask.class,
        //            SyncTask.class,
        //            JUnitTask.class,
        //            MavenDepsTask.class,
        //            IdeaModuleTask.class,
        //            PrintAllTasksTask.class
        //    );
        @JvmField
        val taskFieldChanges: MutableSet<FieldChange> = HashSet()

        @JvmField
        val FIELD_CHANGES: MutableSet<FieldChange> = java.util.Set.of<FieldChange>(
            AnnotationEqualsFieldChange(),
            BooleanFieldChange(),
            StringProviderFieldChange(),
            ClosureFieldChange(),
            DirectoryProviderFieldChange(),
            IncrementalProductsProviderFieldChange(),
            ListFieldChange(),
            MapFieldChange(),
            ProductsProviderFieldChange(),
            StringField()
        )

        @JvmStatic
        fun joinLogParts(vararg parts: Any?): String {
            val text = StringBuilder()
            for (part in parts) text.append(part)
            return text.toString()
        }
    }
}
