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
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.ModuleRegistry
import com.github.kostyasha.yabuild.build.BuildPlan
import com.github.kostyasha.yabuild.build.BuildPlanExecutor
import com.github.kostyasha.yabuild.build.DefaultTaskExecutor
import com.github.kostyasha.yabuild.build.SequentialBuildPlanExecutor
import com.github.kostyasha.yabuild.dsl.ConfigurationLanguages
import com.github.kostyasha.yabuild.dsl.ProjectSpec
import com.github.kostyasha.yabuild.dsl.ScriptBytecode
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
 * Project contains [Modules].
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
) {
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
    open val moduleRegistry = ModuleRegistry(this)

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
        try {
            val projectPlugin = serviceClass.getConstructor(Project::class.java)
                .newInstance(this)

            if (name != null) {
                projectPlugin.setName(name)
                //            final ProjectService projectService = serviceClass.getConstructor(String.class, Project.class)
//                    .newInstance(name, this);
//            namedServices.put(name, projectService);
            }
            plugins.add(projectPlugin)
        } catch (e: InstantiationException) {
            throw YABuildException(e)
        } catch (e: IllegalAccessException) {
            throw YABuildException(e)
        } catch (e: NoSuchMethodException) {
            throw YABuildException(e)
        } catch (e: InvocationTargetException) {
            throw YABuildException(e)
        }
    }

    /**
     * Project plugins can add things to Modules.
     */
    open fun pluginsApply(module: Module?) {
        plugins.forEach(Consumer { ps: ProjectPlugin? -> ps!!.apply(module) })
    }

    open fun startAllTasks(): BuildPlan {
        return executeTasksAll()
    }

    open fun startTask(taskPath: String?): BuildPlan {
        return executeTask(taskPath)
    }

    open fun executeTask(taskPath: String?): BuildPlan {
        val buildPlan = createBuildPlan(taskPath)
        buildPlanExecutor.execute(buildPlan)
        logln("Total execution time: ", buildPlan.totalTime.toString(), " ms")
        return buildPlan
    }

    private fun executeTasksAll(): BuildPlan {
        val buildPlan = createBuildPlan(null)
        buildPlanExecutor.execute(buildPlan)
        logln("Total execution time: ", buildPlan.totalTime.toString(), " ms")
        return buildPlan
    }

    open fun createBuildPlan(taskPath: String?): BuildPlan {
        val graphTaskNode = if (taskPath == null) null else TaskPathResolver.fromTaskPath(taskPath)
        val subGraphForTask: Graph<GraphTaskNode, GraphTaskEdge> = mGraph.getSubGraphForTask(graphTaskNode)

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
        // read yabuild_settings if exists
        val projectFile = configurationLanguages.find(projectDir, "yabuild_project")

        val projectSpec: ProjectSpec
        if (projectFile != null) {
            projectSpec = parseProject(projectFile, this.isCacheable)
        } else {
            projectSpec = ProjectSpec()
        }

        if (projectSpec.getDebug() != null) {
            this.isDebug = projectSpec.getDebug()!!
        }

        for (entry in projectSpec.serviceEntries) {
            val clazz = entry.clazz
            val named = entry.named
            registerNamedService(named, requireNotNull(clazz))
        }

        if (configurationLanguages.find(projectDir, "yabuild_module") != null) {
            // auto add parent module
            if (!projectSpec.includeModules.contains("")) {
                projectSpec.includeModules.add("")
            }
        }

        moduleRegistry.loadFromPaths(projectSpec.includeModules)

        mGraph.fillModules(moduleRegistry.allModules)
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
        init {
            System.setProperty("slf4j.provider", "ch.qos.logback.classic.spi.LogbackServiceProvider")
        }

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
