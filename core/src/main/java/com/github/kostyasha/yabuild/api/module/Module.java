package com.github.kostyasha.yabuild.api.module;

import com.github.kostyasha.yabuild.api.IndentPrintStream;
import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.TaskParent;
import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.api.action.ModifyAction;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.build.BuildPlan;
import com.github.kostyasha.yabuild.dsl.ModuleSpec;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin;
import com.github.kostyasha.yabuild.plugins.module.ModulePluginInstance;
import com.github.kostyasha.yabuild.plugins.module.TasksModulePlugin;
import edu.umd.cs.findbugs.annotations.CheckForNull;
import groovy.lang.Binding;
import groovy.lang.Closure;
import org.codehaus.plexus.classworlds.realm.ClassRealm;
import org.codehaus.plexus.classworlds.realm.DuplicateRealmException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.PrintStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.github.kostyasha.yabuild.utils.TaskPathResolver.normalizeToAbsolutePath;
import static java.util.Collections.emptySet;

/**
 * Module belong to Project and contains ModulePlugins.
 * One of hardcoded is "tasks" module plugin.
 * During DSL loading to this module may be contributed modifications.
 * I.e. task from other module modify task arguments in this module.
 * Such modifications should be applied after DSL files load and before dependency tree resolution.
 */
public class Module implements TaskParent {
    public static final Logger log = LoggerFactory.getLogger(Module.class);

    private static final String LOG_INDENT = " ";
    // project which module belong to.
    private final Project project;

    // contains initialised plugins
    final List<ModulePluginInstance> plugins = new ArrayList<>();

    private final List<ModifyAction> modifyActions = new ArrayList<>();
    private final IndentPrintStream printStream;

    private final TasksModulePlugin tasks;
    private final ClassRealm realm;
    public Map<String, Integer> lineMapping = new HashMap<>();

    private String description;
    private String name;

    // TODO from project root
    private String path;

    private final File moduleDir;

    // virtual path from the root
    private String modulePath;

    // may be created but not filled with data
    public Module(String moduleName, Project project, File moduleDir) {
        this.name = moduleName;
        this.project = project;
        this.moduleDir = moduleDir;
        try {
            this.realm = project.getClassWorld().newRealm(name, Thread.currentThread().getContextClassLoader());
        } catch (DuplicateRealmException e) {
            throw new YABuildException(e);
        }
        this.printStream = new IndentPrintStream(project.getPrintStream(), LOG_INDENT);
        // builtin
        this.tasks = new TasksModulePlugin("tasks", this, project.getModuleRegistry());

        addPluginInstance(new TasksModulePluginInstance("tasks", this, tasks));
    }

    public TasksModulePlugin getTasksPlugin() {
        return tasks;
    }

    public synchronized void addPluginInstance(ModulePluginInstance modulePluginInstance) {
        plugins.add(modulePluginInstance);
    }

    /**
     * @return DSL object.
     */
    public Object initPlugin(Map<String, Object> args) {
        String id = (String) args.get("name");
        String taskName = (String) args.get("task");
        String modulePath = (String) args.get("module");
        Object pluginId = args.get("pluginId");
        Object pluginClass = args.get("pluginClass");
        String bindAs = (String) args.get("bindAs");

        ModulePluginInstance pluginInstance;

        if (modulePath != null) {
            logln("Loading module for plugin: ", modulePath);
            getProject().getModuleRegistry().loadFromPaths(Collections.singletonList(modulePath));
            logln("Building plugin module task: ", taskName);
            Module module = getProject().getModuleRegistry().getOrCreateModule("//" + modulePath);
            getProject().getMGraph().fillModules(Map.of("//" + modulePath, module));
            BuildPlan buildPlan = getProject().executeTask("//" + modulePath + ":" + taskName);
            TaskResult result = buildPlan.getLastTask().getResult();
            if (result.getOrdinal() < TaskResult.SUCCESS.getOrdinal()) {
                throw new YABuildException("Failed to build plugin module task");
            }
            Object output = buildPlan.getLastTask().getOutput();
            Set<URL> urls = new HashSet<>();
            // todo migrate from URL
            try {
                if (output instanceof ProductsProvider pp) {
                    for (Product p : pp.get()) {
                        urls.add(p.getSrcFile().toURI().toURL());
                    }
                } else if (output instanceof Product product) {
                    urls.add(product.getSrcFile().toURI().toURL());
                }
            } catch (MalformedURLException e) {
                throw new YABuildException(e);
            }
            pluginInstance = new ClassModulePluginInstance(bindAs, (String) pluginId, urls, this);
        } else if (pluginClass != null) {
            pluginInstance = new ClassModulePluginInstance(bindAs, (Class<?>) pluginClass, emptySet(), this);
        } else {
            throw new YABuildException("No plugin specified");
        }

        addPluginInstance(pluginInstance);

        return pluginInstance.getDSL();
    }

    public ClassRealm getRealm() {
        return realm;
    }

    @CheckForNull
    public ModulePlugin findModulePlugin(String name) {
        for (ModulePluginInstance ms : plugins) {
            if (name.equals(ms.getBindAs())) {
                return ms.getModulePlugin();
            }
        }
        return null;
    }

    /**
     * Fill binding with module specific variables.
     */
    public void fillBinding(Binding binding) {
        for (ModulePluginInstance mpi : getPlugins()) {
            if (mpi.getDSL() != null) {
                binding.setProperty(mpi.getBindAs(), mpi.getDSL());
            }
        }

        for (ModulePluginInstance mpi : getPlugins()) {
            if (mpi.getModulePlugin().getDSL() != null) {
                binding.setVariable(mpi.getBindAs(), mpi.getDSL());
            }
        }
    }

    public void fillBinding(Closure<?> cl) {
        for (ModulePluginInstance mpi : getPlugins()) {
            if (mpi.getDSL() != null && mpi.getBindAs() != null) {
                cl.setProperty(mpi.getBindAs(), mpi.getDSL());
            }
        }
    }

    public void fillFromModuleSpec(ModuleSpec moduleSpec) {
        if (moduleSpec.getDescription() != null) {
            description = moduleSpec.getDescription();
        }
    }

    public String getName() {
        return name;
    }

    @Override
    public String getPath() {
        if (modulePath == null) {
            return "//";
        }
        return normalizeToAbsolutePath(modulePath);
    }

    @Override
    public String getFullPath() {
        return getPath();
    }

    @Override
    public synchronized String resolveTaskId(AbstractTask task, String id) {
        // task names are unique under Module
        if (id == null) {
            return task.getTaskName();
        }
        return task.getTaskName() + "." + id;
    }

    public void setName(String name) {
        log.debug("Setting name {}", name);
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public AbstractTask getTask(String taskName) {
        final TaskInstance taskInstance = getTasksPlugin().getTaskInstances().get(taskName);
        if (taskInstance == null) {
            throw new IllegalArgumentException("Task '" + taskName + "' doesn't exist!");
        }

        return taskInstance.getTask();
    }

    /**
     * Module internal modifications.
     */
    public void applyLocalModifications() {
        getTasksPlugin().applyModifications();
    }

    public void applyExternalModifications() {
        modifyActions.forEach(modifyAction -> modifyAction.apply(project));
    }

    public void addModifyAction(ModifyAction modifyAction) {
        modifyActions.add(modifyAction);
    }

    public void initPlugin(ModulePluginInstance modulePlugin) {
        plugins.add(modulePlugin);
    }

    public List<ModulePluginInstance> getPlugins() {
        return plugins;
    }

    public TaskInstance getTaskInstance(String taskName) {
        return getTasksPlugin().getDSL().named(expandTaskName(taskName));
    }

    private String expandTaskName(String taskName) {
        return taskName;
    }

    private void accept(ModifyAction action) {
        action.apply(project);
    }

    public void setPath(String modulePath) {
        this.modulePath = modulePath;
    }

    public Project getProject() {
        return project;
    }

    public File getModuleDir() {
        return moduleDir;
    }

    public File dir(String child) {
        return new File(moduleDir, child);
    }

    @Override
    public File file(String child) {
        return new File(moduleDir, child);
    }

    @Override
    public TaskParent getParent() {
        return this;
    }

    @Override
    public void log(Object... objects) {
        project.log(LOG_INDENT);
        project.log(objects);
    }

    @Override
    public void logln(Object... objects) {
        project.logln(objects);
    }

    public PrintStream getPrintStream() {
        return printStream;
    }

}
