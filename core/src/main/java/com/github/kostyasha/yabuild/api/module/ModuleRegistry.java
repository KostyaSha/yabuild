package com.github.kostyasha.yabuild.api.module;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.api.action.ModifyAction;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.graph.GraphTaskNode;
import com.github.kostyasha.yabuild.utils.TaskPathResolver;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The place (in Project) where all modules are registered.
 */
public class ModuleRegistry {
    private final Project project;
    // module fullpath -> module object
    private final Map<String, Module> modules = new ConcurrentHashMap<>();

    /**
     * One module may want modify something in other module.
     * While loading this module other may not be still loaded,
     * so we save modification and apply after loading everything.
     */
    private final List<ModifyAction> modifyActions = new ArrayList<>();

    public ModuleRegistry(Project project) {
        this.project = project;
    }

    public synchronized void register(String path, Module module) throws YABuildException {
        if (modules.containsKey(path)) {
            throw new YABuildException("Module '" + path + "' is already registered!");
        }
        modules.put(path, module);
    }

    public synchronized Module getOrCreateModule(String moduleFullPath) {
        Module module = modules.get(moduleFullPath);
        if (module == null) {
            String moduleName = TaskPathResolver.normalizeToAbsolutePath(moduleFullPath);
            module = new Module(moduleName, project, project.file(moduleFullPath));
//            module.setName(moduleName);
            module.setPath(moduleFullPath);
            modules.put(moduleFullPath, module);
        }

        return module;
    }

    public Map<String, Module> getAllModules() {
        return modules;
    }

    public void loadFromPaths(List<String> includeModules) throws YABuildException {
        final ModulesSpecLoader modulesSpecLoader = new ParallelAllModulesSpecLoader(project);
        modulesSpecLoader.loadAllModules(includeModules);
        applyModulesModifications();
    }

    /**
     * Module may contain modifications. I.e. to other modules.
     */
    public void applyModulesModifications() {
        modules.values().forEach(Module::applyExternalModifications);
    }

    public AbstractTask getTask(String taskPath) {
        final TaskInstance taskInstance = getTaskInstance(taskPath);
        final AbstractTask task = taskInstance.getTask();
        if (task == null) {
            throw new IllegalArgumentException("Task '" + taskInstance.getTaskName() + "' doesn't exist!");
        }

        return task;
    }

    public TaskInstance getTaskInstance(String taskPath) {
        final GraphTaskNode graphTaskNode = TaskPathResolver.fromTaskPath(taskPath);
        final Module module = getOrCreateModule(graphTaskNode.getModulePath());

        return module.getTaskInstance(graphTaskNode.getTaskName());
    }

}
