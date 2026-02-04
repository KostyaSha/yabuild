package com.github.kostyasha.yabuild.api;

import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.dsl.TaskSpec;
import groovy.lang.Closure;

import javax.annotation.CheckForNull;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Info for future Task creation.
 */
public class TaskInstance {
    Class<? extends AbstractTask> taskClass;

    @CheckForNull
    final Module module;

    private String taskName;
    /**
     * If it null, then task was not registered.
     */
    @CheckForNull
    private TaskSpec taskSpec;
    private AbstractTask task;

    private final List<Closure<?>> modifyClosures = new ArrayList<>();
    private final List<TaskInstance> dependencies = new ArrayList<>();

    /**
     * Object that contains and collects info for dep resolution and future Task creation.
     *
     * @param module    - holder
     * @param taskClass - if null, then task must be registered later.
     */
    public TaskInstance(Module module, Class<? extends AbstractTask> taskClass) {
        this.module = module;
        this.taskClass = taskClass;
    }

    @CheckForNull
    public Module getModule() {
        return module;
    }

    public void setTaskName(String taskName) {
        this.taskName = taskName;
    }

    public String getTaskName() {
        return taskName;
    }

    public Class<? extends AbstractTask> getTaskClass() {
        return taskClass;
    }

    public void setTaskSpec(TaskSpec taskSpec) {
        this.taskSpec = taskSpec;
    }

    public TaskSpec getTaskSpec() {
        return taskSpec;
    }

    public void setTask(AbstractTask task) {
        this.task = task;
    }

    /**
     * Creates Task and wires it's dependencies.
     * Initialise fields only before task execution when it's deps are built.
     */
    public synchronized AbstractTask createTask() {
        final Class<? extends AbstractTask> taskClass = getTaskClass();
        try {
            // materialize task object
            if (taskClass == null) {
                throw new IllegalStateException("Task " + taskName + " wasn't registered");
            }

            AbstractTask task = taskClass.getDeclaredConstructor().newInstance();
            setTask(task);
            task.setTaskName(taskName);

            if (module == null) {
                throw new IllegalStateException("Can't create a real Task, because TaskInstance contains null module!");
            }
            task.setModule(module);

            if (taskSpec != null) {
                task.setDescription(taskSpec.getDescription());
                task.setOtherProperties(taskSpec.getOtherProperties());
                taskSpec.getOtherProperties().values().stream()
                        .filter(value -> value instanceof TaskInstance)
                        .map(value -> (TaskInstance) value)
                        .forEach(dependencies::add);
            }

            // wire dependencies defined in `depends()` DSL.
            // Graph can't be cycled, so recursion shouldn't happen here.
            dependencies.stream().map(dep -> module.getProject()
                            .getModuleRegistry()
                            .getTask(dep.getFullPath()))
                    .forEach(task::addDepends);
            return task;
        } catch (Throwable e) {
            throw new RuntimeException("Task name: " + taskName, e);
        }
    }

    public synchronized AbstractTask getTask() {
        if (task == null) {
            task = createTask();
        }

        return task;
    }

    public void addModifyClosure(Closure<?> closure) {
        modifyClosures.add(closure);
    }

    /**
     * Must be applied before tasks dependency resolution as it may change deps.
     */
    public void applyModifications() {
        if (taskSpec == null) {
            throw new IllegalStateException("Task '" + taskName + "' not registered!");
        }

        modifyClosures.forEach(closure -> {
            closure.setDelegate(taskSpec);
            closure.setResolveStrategy(Closure.DELEGATE_FIRST);
            closure.call(taskSpec);
        });
    }

    public String getFullPath() {
        return module.getPath() + ":" + taskName;
    }

    public void adddepends(TaskInstance... instances) {
        this.dependencies.addAll(Arrays.asList(instances));
    }

    public <T extends AbstractTask> void setTaskClass(Class<T> taskClass) {
        this.taskClass = taskClass;
    }
}
