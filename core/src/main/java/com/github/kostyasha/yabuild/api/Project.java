package com.github.kostyasha.yabuild.api;

import com.github.kostyasha.yabuild.api.io.InputProvider;
import com.github.kostyasha.yabuild.api.io.OutputProvider;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.field.FieldsInitializer;
import com.github.kostyasha.yabuild.api.io.field.SequentialFieldsInitializer;
import com.github.kostyasha.yabuild.api.io.field.FieldsProcessor;
import com.github.kostyasha.yabuild.api.io.field.SequientialFieldsProcessor;
import com.github.kostyasha.yabuild.api.io.field.change.AnnotationEqualsFieldChange;
import com.github.kostyasha.yabuild.api.io.field.change.BooleanFieldChange;
import com.github.kostyasha.yabuild.api.io.field.change.ClosureFieldChange;
import com.github.kostyasha.yabuild.api.io.field.change.DirectoryProviderFieldChange;
import com.github.kostyasha.yabuild.api.io.field.change.FieldChange;
import com.github.kostyasha.yabuild.api.io.field.change.IncrementalProductsProviderFieldChange;
import com.github.kostyasha.yabuild.api.io.field.change.ListFieldChange;
import com.github.kostyasha.yabuild.api.io.field.change.MapFieldChange;
import com.github.kostyasha.yabuild.api.io.field.change.ProductsProviderFieldChange;
import com.github.kostyasha.yabuild.api.io.field.change.StringField;
import com.github.kostyasha.yabuild.api.io.field.change.StringProviderFieldChange;
import com.github.kostyasha.yabuild.api.io.field.transform.DirectoryBuilderToDirectoryProvider;
import com.github.kostyasha.yabuild.api.io.field.transform.FieldTransform;
import com.github.kostyasha.yabuild.api.io.field.transform.IncrementalProductsProviderToProductsProvider;
import com.github.kostyasha.yabuild.api.io.field.transform.IntegerToStringTransform;
import com.github.kostyasha.yabuild.api.io.field.transform.ListStringToStringsProviderTransform;
import com.github.kostyasha.yabuild.api.io.field.transform.ListToIncrementalProductsProviderTransform;
import com.github.kostyasha.yabuild.api.io.field.transform.ListToProductsProviderTransform;
import com.github.kostyasha.yabuild.api.io.field.transform.ProductBuilderToIncrementalProductsProvider;
import com.github.kostyasha.yabuild.api.io.field.transform.ProductsBuilderToProductsProvider;
import com.github.kostyasha.yabuild.api.io.field.transform.ProductProviderToListFieldTransform;
import com.github.kostyasha.yabuild.api.io.field.transform.ProductsProviderToIncrementalProductsProvider;
import com.github.kostyasha.yabuild.api.io.field.transform.SetToProductsProviderTransform;
import com.github.kostyasha.yabuild.api.io.field.transform.StringProviderToStringTransform;
import com.github.kostyasha.yabuild.api.io.field.transform.StringToStringProviderTransform;
import com.github.kostyasha.yabuild.api.io.field.transform.StringToStringsProviderTransform;
import com.github.kostyasha.yabuild.api.io.field.transform.TaskInstanceToObjectTransform;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.api.module.ModuleRegistry;
import com.github.kostyasha.yabuild.build.BuildPlan;
import com.github.kostyasha.yabuild.build.BuildPlanExecutor;
import com.github.kostyasha.yabuild.build.DefaultTaskExecutor;
import com.github.kostyasha.yabuild.build.SequentialBuildPlanExecutor;
import com.github.kostyasha.yabuild.dsl.GroovyScripts;
import com.github.kostyasha.yabuild.dsl.ProjectSpec;
import com.github.kostyasha.yabuild.dsl.ServiceEntry;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.graph.TasksGraph;
import com.github.kostyasha.yabuild.graph.GraphTaskNode;
import com.github.kostyasha.yabuild.graph.GraphTaskEdge;
import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin;
import com.github.kostyasha.yabuild.utils.ExtensionFinder;
import com.github.kostyasha.yabuild.utils.TaskPathResolver;
import com.github.kostyasha.yabuild.logging.BuildLogger;
import com.github.kostyasha.yabuild.logging.BuildLoggerKt;
import com.github.kostyasha.yabuild.logging.ConsoleBuildLogger;
import groovy.lang.Binding;
import groovy.lang.Closure;
import groovy.lang.GroovyClassLoader;
import groovy.lang.GroovyCodeSource;
import groovy.util.DelegatingScript;
import org.codehaus.groovy.control.CompilerConfiguration;
import org.codehaus.groovy.control.customizers.ImportCustomizer;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.codehaus.plexus.classworlds.ClassWorld;
import org.jgrapht.Graph;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static java.util.Arrays.asList;

/**
 * The heart of all project handling.
 * Project contains [Modules].
 * </p>
 * 1) Load all files into Specs.
 * 2) fill graph with requested (all) tasks info
 * 3) calculate task dependencies into build order.
 * 4) build buildplan
 */
public class Project {
    static {
        System.setProperty("slf4j.provider", "ch.qos.logback.classic.spi.LogbackServiceProvider");
    }

    public static final Logger log = LoggerFactory.getLogger(Project.class);

    public static final String PROJECT_FILE = "yabuild_project.groovy";
    public static final String MODULE_FILE = "yabuild_module.groovy";
    public static final String KOTLIN_MODULE_FILE = "yabuild_module.kts";

    public static final String PROJECT_TMPDIR = ".prjyabuild";
    public static final String MODULE_TMPDIR = ".yabuild";
    public static final String TASK_STATE_FILE = ".state.bin";
    public static final String CONFIG_DIR_HOME = ".yabuild";

    private final ClassWorld classWorld = new ClassWorld();

    // core functionality
    final ModuleRegistry moduleRegistry;

    final ProjectFileSystem projectFileSystem;
    final TasksGraph mGraph = new TasksGraph();

    //    Map<String, ProjectService> namedServices = new ConcurrentHashMap<>();
    List<ProjectPlugin> plugins = new ArrayList<>();

    final File projectDir;

    private boolean debug = true;

    private final FieldsProcessor fieldsProcessor;
    private final GroovyScripts groovyScripts = new GroovyScripts();
    private final DefaultTaskExecutor taskExecutor;
    private BuildPlanExecutor buildPlanExecutor;
    private final PrintStream printStream;
    private final BuildLogger buildLogger;
    private final FieldsInitializer fieldsInitializer;


    // classes that can be inputed from DSL script
    final List<Class<?>> inputClasses = asList(
            Boolean.class,
            String.class,
            TaskInstance.class,
            InputProvider.class,
            Closure.class,
            Map.class,
            List.class,
//            IsolationMode.class,
            Product.class
    );

    // classes that allowed in Task java object
    final List<Class<?>> inputResultedClasses = asList(
            Boolean.class,
            String.class,
            InputProvider.class,
            Closure.class,
            Map.class,
            List.class
//            IsolationMode.class
    );

    // Transform 'inputClasses' into 'inputResultedClasses'
    // TODO rework
    final List<FieldTransform<?>> transformers = asList(
            new IntegerToStringTransform(),
            new StringToStringsProviderTransform(),
            new ListStringToStringsProviderTransform(),
            new DirectoryBuilderToDirectoryProvider(),
            new IncrementalProductsProviderToProductsProvider(),
            new ListToIncrementalProductsProviderTransform(),
            new ListToProductsProviderTransform(),
            new SetToProductsProviderTransform(),
            new ProductBuilderToIncrementalProductsProvider(),
            new ProductsBuilderToProductsProvider(),
            new ProductProviderToListFieldTransform(),
            new ProductsProviderToIncrementalProductsProvider(),
            new StringProviderToStringTransform(),
            new StringToStringProviderTransform(),
            new TaskInstanceToObjectTransform()
    );

    final List<Class<?>> outputClasses = asList(
            String.class,
            OutputProvider.class,
            Product.class
    );

//    // pre-imports into DSL script
//    public final static List<Class<?>> PREIMPORTED = asList(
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

    public static final Set<FieldChange> taskFieldChanges = new HashSet<>();

    public static final Set<FieldChange> FIELD_CHANGES = Set.of(
            new AnnotationEqualsFieldChange(),
            new BooleanFieldChange(),
            new StringProviderFieldChange(),
            new ClosureFieldChange(),
            new DirectoryProviderFieldChange(),
            new IncrementalProductsProviderFieldChange(),
            new ListFieldChange(),
            new MapFieldChange(),
            new ProductsProviderFieldChange(),
            new StringField()
    );

    public final Set<Class<? extends AbstractTask>> preimportedTasks;
    private boolean cacheable = false;

    public Project(File projectDir) throws YABuildException {
        this(projectDir, new ConsoleBuildLogger(new OutputStreamWriter(System.out, StandardCharsets.UTF_8), false));
    }

    public Project(File projectDir, BuildLogger buildLogger) throws YABuildException {
        this.buildLogger = buildLogger;
        this.printStream = BuildLoggerKt.logStream(buildLogger, null);
        final File tmpDir = new File(".yabuild/internal/tmpdir");
        tmpDir.mkdirs();
        System.setProperty("java.io.tmpdir", tmpDir.getAbsolutePath());
        System.setProperty("java.awt.headless", "true");
        this.projectDir = projectDir;
        projectFileSystem = new ProjectFileSystem(projectDir);
        moduleRegistry = new ModuleRegistry(this);
        initTaskFieldChanges();

        fieldsProcessor = new SequientialFieldsProcessor(taskFieldChanges);
//        final List<FieldTransform<?>> transformers = new ArrayList<>();
        preimportedTasks = getPreimportedTasks();

        fieldsInitializer = new SequentialFieldsInitializer(inputClasses, inputResultedClasses, transformers);
        taskExecutor = new DefaultTaskExecutor(fieldsProcessor);
        buildPlanExecutor = new SequentialBuildPlanExecutor(taskExecutor);

    }

    private void initTaskFieldChanges() {
        taskFieldChanges.addAll(FIELD_CHANGES);
        for (Class<? extends FieldChange> fieldChange : ExtensionFinder.findExtensions(FieldChange.class)) {
            try {
                taskFieldChanges.add(fieldChange.getDeclaredConstructor().newInstance());
            } catch (InstantiationException | InvocationTargetException | NoSuchMethodException |
                     IllegalAccessException e) {
                throw new YABuildException(e);
            }
        }
    }

    public Set<Class<? extends AbstractTask>> getPreimportedTasks() {
        return ExtensionFinder.findExtensions(AbstractTask.class);
    }

    public ClassWorld getClassWorld() {
        return classWorld;
    }

    public void registerNamedService(String name, Class<ProjectPlugin> serviceClass)
            throws YABuildException {
        try {
            final ProjectPlugin projectPlugin = serviceClass.getConstructor(Project.class)
                    .newInstance(this);

            if (name != null) {
                projectPlugin.setName(name);
//            final ProjectService projectService = serviceClass.getConstructor(String.class, Project.class)
//                    .newInstance(name, this);
//            namedServices.put(name, projectService);
            }
            plugins.add(projectPlugin);
        } catch (InstantiationException | IllegalAccessException |
                 NoSuchMethodException | InvocationTargetException e) {
            throw new YABuildException(e);
        }
    }

    /**
     * Project plugins can add things to Modules.
     */
    public void pluginsApply(Module module) {
        plugins.forEach(ps -> ps.apply(module));
    }

    public boolean isDebug() {
        return debug;
    }

    public TasksGraph getMGraph() {
        return mGraph;
    }

    public BuildPlan startAllTasks() {
        return executeTasksAll();
    }

    public BuildPlan startTask(String taskPath) {
        return executeTask(taskPath);
    }

    public BuildPlan executeTask(String taskPath) {
        final BuildPlan buildPlan = createBuildPlan(taskPath);
        buildPlanExecutor.execute(buildPlan);
        logln("Total execution time: ", buildPlan.getTotalTime().toString(), " ms");
        return buildPlan;
    }

    private BuildPlan executeTasksAll() {
        final BuildPlan buildPlan = createBuildPlan(null);
        buildPlanExecutor.execute(buildPlan);
        logln("Total execution time: ", buildPlan.getTotalTime().toString(), " ms");
        return buildPlan;
    }

    public BuildPlan createBuildPlan(@Nullable String taskPath) {
        final GraphTaskNode graphTaskNode = (taskPath == null) ? null : TaskPathResolver.fromTaskPath(taskPath);
        final Graph<GraphTaskNode, GraphTaskEdge> subGraphForTask = mGraph.getSubGraphForTask(graphTaskNode);

        final ArrayList<GraphTaskNode> buildOrder = TasksGraph.generateBuildOrder(subGraphForTask);
        if (debug) {
            TasksGraph.printBuildOrder(buildOrder, printStream);
        }
        // wire dependencies in task instances
        buildOrder.forEach(node -> {
            final TaskInstance taskInstance = moduleRegistry.getTaskInstance(node.getFullPath());
            subGraphForTask.outgoingEdgesOf(node).forEach(edge -> {
                final GraphTaskNode n = edge.getTaskDescriptorTarget();
                taskInstance.adddepends(moduleRegistry.getTaskInstance(n.getFullPath()));
            });
        });
        // create Task's from TaskInstance's
        final List<AbstractTask> tasks = buildOrder.stream()
                .map(node -> moduleRegistry.getTask(node.getFullPath()))
                .toList();

        final BuildPlan buildPlan = new BuildPlan(subGraphForTask, tasks);
        return buildPlan;
    }

    public BuildPlan createBuildPlanFromTasks(@Nullable String taskPath) {
        final GraphTaskNode graphTaskNode = (taskPath == null) ? null : TaskPathResolver.fromTaskPath(taskPath);
        final Graph<GraphTaskNode, GraphTaskEdge> subGraphForTask = mGraph.getSubGraphForTask(graphTaskNode);

        final ArrayList<GraphTaskNode> buildOrder = TasksGraph.generateBuildOrder(subGraphForTask);
        if (debug) {
            TasksGraph.printBuildOrder(buildOrder, printStream);
        }
        // wire dependencies in task instances
        buildOrder.forEach(node -> {
            final AbstractTask task = moduleRegistry.getTask(node.getFullPath());
            subGraphForTask.outgoingEdgesOf(node).forEach(edge -> {
                final GraphTaskNode n = edge.getTaskDescriptorTarget();
                task.addDepends(moduleRegistry.getTask(n.getFullPath()));
            });
        });
        // create Task's from TaskInstance's
        final List<AbstractTask> tasks = buildOrder.stream()
                .map(node -> moduleRegistry.getTask(node.getFullPath()))
                .toList();

        final BuildPlan buildPlan = new BuildPlan(subGraphForTask, tasks);
        return buildPlan;
    }

    public void loadRequired() throws IOException {
    }

    /**
     * Read project config, load it's module's specs.
     * May not be called if we create Modules programmatically.
     */
    public void loadProject() throws YABuildException {
        // read yabuild_settings if exists
        File projectFile = file(PROJECT_FILE);

        ProjectSpec projectSpec;
        if (projectFile.exists()) {
            projectSpec = parseProject(projectFile, cacheable);
        } else {
            projectSpec = new ProjectSpec();
        }

        if (projectSpec.getDebug() != null) {
            debug = projectSpec.getDebug();
        }

        for (ServiceEntry entry : projectSpec.getServiceEntries()) {
            final Class<ProjectPlugin> clazz = entry.getClazz();
            final String named = entry.getNamed();
            registerNamedService(named, clazz);
        }

        if (file(MODULE_FILE).exists() || file(KOTLIN_MODULE_FILE).exists()) {
            // auto add parent module
            if (!projectSpec.getIncludeModules().contains("")) {
                projectSpec.getIncludeModules().add("");
            }
        }

        moduleRegistry.loadFromPaths(projectSpec.getIncludeModules());

        mGraph.fillModules(moduleRegistry.getAllModules());
    }

    /**
     * Bind project file to ProjectSpec object.
     */
    public ProjectSpec parseProject(File projectPath, boolean cacheable) throws YABuildException {
        DelegatingScript script = null;
        if (cacheable) {
            try {
                final GroovyClassLoader groovyClassLoader = new GroovyClassLoader(this.getClass().getClassLoader());
                groovyClassLoader.addClasspath("target/groovy");
                final String modClass = ("mobile_fw.project.yabuild_project")
                        .replace("/", ".")
                        .replace("-", "_");
                final Class<?> aClass = groovyClassLoader.loadClass(modClass);

                if (aClass != null) {
                    script = (DelegatingScript) InvokerHelper.createScript(aClass, new Binding());
                }
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        }

        if (script == null) {
            final CompilerConfiguration cc = new CompilerConfiguration();
            cc.setScriptBaseClass(DelegatingScript.class.getName());
            if (debug) {
                cc.setTargetDirectory("target/groovy");
            }

            final ImportCustomizer importCustomizer = new ImportCustomizer();
            preimportedTasks.forEach(cl -> importCustomizer.addImports(cl.getName()));
            cc.addCompilationCustomizers(importCustomizer);

            try {
                script = groovyScripts.parseScript(getClass().getClassLoader(), new Binding(), cc,
                        new GroovyCodeSource(projectPath, cc.getSourceEncoding()));
            } catch (IOException e) {
                throw new YABuildException(e);
            }
        }

        final ProjectSpec projectSpec = new ProjectSpec();
        script.setDelegate(projectSpec);
        script.run();

        log.debug("Processed projectSpec: {}", projectSpec);
        return projectSpec;
    }

    public ModuleRegistry getModuleRegistry() {
        return moduleRegistry;
    }

    public void setDebug(boolean debug) {
        this.debug = debug;
    }

    public File getProjectDir() {
        return projectDir;
    }

    public File file(String child) {
        return new File(projectDir, child);
    }

    public File dir(String child) {
        return new File(projectDir, child);
    }

    public void logln(Object... objects) {
        printStream.println(joinLogParts(objects));
    }

    public void log(Object... objects) {
        printStream.print(joinLogParts(objects));
    }

    public static String joinLogParts(Object... parts) {
        StringBuilder text = new StringBuilder();
        for (Object part : parts) text.append(part);
        return text.toString();
    }

    public PrintStream getPrintStream() {
        return printStream;
    }

    public BuildLogger getBuildLogger() {
        return buildLogger;
    }

    public BuildPlanExecutor getBuildPlanExecutor() {
        return buildPlanExecutor;
    }

    public FieldsProcessor getFieldsProcessor() {
        return fieldsProcessor;
    }

    public FieldsInitializer getFieldsInitializer() {
        return fieldsInitializer;
    }

    public GroovyScripts getGroovyScripts() {
        return groovyScripts;
    }

    public void setBuildPlanExecutor(BuildPlanExecutor executor) {
        buildPlanExecutor = java.util.Objects.requireNonNull(executor);
    }

    public DefaultTaskExecutor getTaskExecutor() {
        return taskExecutor;
    }

    public boolean isCacheable() {
        return cacheable;
    }
}
