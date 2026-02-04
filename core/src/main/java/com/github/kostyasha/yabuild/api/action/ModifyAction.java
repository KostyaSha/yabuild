package com.github.kostyasha.yabuild.api.action;

import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.dsl.TaskSpec;
import groovy.lang.Closure;

public class ModifyAction implements Action<Project> {

    private final Module contextModule;
    private final String taskPath;
    private final Closure<?> modifyClosure;

    /**
     * We need remember module to know full path for dependency.
     *
     * @param contextModule context of modification.
     */
    public ModifyAction(Module contextModule, String taskPath, Closure<?> modifyClosure) {
        this.contextModule = contextModule;
        this.taskPath = taskPath;
        this.modifyClosure = modifyClosure;
    }

    @Override
    public void apply(Project project) {
        final TaskInstance taskInstance = project.getModuleRegistry().getTaskInstance(taskPath);

        final TaskSpec taskSpec = taskInstance.getTaskSpec();
        if (taskSpec == null) {
            throw new IllegalStateException("Task spec must exist for: " + taskInstance.getTaskName());
//            taskInstance.setTaskSpec(GroovySpec.bind(TaskSpec.class, modifyClosure));
        }

        taskSpec.setContextModule(contextModule);
        modifyClosure.setDelegate(taskSpec);
        modifyClosure.setResolveStrategy(Closure.DELEGATE_FIRST);
        modifyClosure.call();
    }
}
