package com.github.kostyasha.yabuild.api;

import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.dsl.GroovySpec;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.dsl.TaskSpec;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.utils.PathUtils;
import com.github.kostyasha.yabuild.utils.ProductUtils;
import groovy.lang.Closure;
import groovy.lang.DelegatesTo;
import groovy.transform.NamedParam;
import groovy.transform.NamedParams;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.ClassUtils;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xml.sax.SAXException;

import javax.xml.parsers.ParserConfigurationException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Class with a real task that should be configured with inputs and executed.
 */
@Extension
public abstract class AbstractTask implements TaskParent {
    private static final Logger log = LoggerFactory.getLogger(AbstractTask.class);
    private static final String INDENT = " ";
    private IndentPrintStream printStream = null;

    private final Map<String, Integer> childTasks = new HashMap<>();

    private Map<String, Object> otherProperties;

    // ref to module which belong
    private Module module;
    // for task-in-task
    private TaskParent parent;

    String description;
    String group;
    String taskName;

    private TaskResult result;

    TaskState previousState;
    TaskState currentState;
    private Map<String, String> implementationClasses;

    /**
     * User specified additional task classification.
     */
    @Input(required = false)
    public String id;

    /**
     * Resolved unique task id under TaskParent holder.
     */
    private String taskId;

    /**
     * Name of the task defined in a task tree and dependencies.
     */
    public void setTaskName(String taskName) {
        this.taskName = taskName;
    }

    public String getTaskName() {
        return taskName;
    }

    private final Set<AbstractTask> dependencies = new HashSet<>();

    public void setModule(Module module) {
        this.module = module;
    }

    public Module getModule() {
        return module;
    }

    /**
     * Used for task dir and output for user.
     */
    public synchronized String getTaskId() {
        if (taskId == null) {
            taskId = getParent().resolveTaskId(this, id);
        }
        return taskId;
    }

    @Override
    public TaskParent getParent() {
        if (parent == null) {
            return module;
        }
        return parent;
    }

    /**
     * Task's file system path.
     */
    @Override
    public String getPath() {
        return getParent().dir(getTaskId()).getPath();
    }

    /**
     * Task's cli full path i.e. '//module/module:taskName'.
     */
    public String getFullPath() {
        // add tail for task-in-task
        if (isInTask()) {
            if (id != null) {
                return getParent().getFullPath() + ":[" + id + "]";
            }
            return getParent().getFullPath() + ":[" + taskName + "]";
        }

        return getParent().getFullPath() + ":" + taskName;
    }

    /**
     * Each call will increase counters. Should be called before task's path calculation and execution.
     */
    @Override
    public synchronized String resolveTaskId(AbstractTask task, String id) {
        String baseName;
        if (id == null) {
            baseName = task.getTaskName();
        } else {
            baseName = task.getTaskName() + "." + id;
        }

        Integer i = childTasks.get(baseName);
        Integer num = i == null ? Integer.valueOf(0) : ++i;
        childTasks.put(baseName, num);

        return baseName + "." + String.format("%03d", num);
    }

    /**
     * When we do task-in-task `callTask` call we want adjust log/path.
     */
    public boolean isInTask() {
        return parent != null && parent != module;
    }

    /**
     * Dependency path.
     */
    public void depends(String... dependency) {
        // only for DSL completion
        throw new IllegalStateException("Don't call it");
    }

    public Set<AbstractTask> getDepends() {
        return dependencies;
    }

    public void addDepends(AbstractTask... deps) {
        dependencies.addAll(Arrays.asList(deps));
    }

//    public void setDepends(Set<Task> depends) {
//        this.dependencies = depends;
//    }

    public synchronized void setOtherProperties(Map<String, Object> otherProperties) {
        this.otherProperties = otherProperties;
    }

    public Map<String, Object> getOtherProperties() {
        return otherProperties;
    }

    public synchronized void clearOtherProperties() {
        otherProperties = null;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getGroup() {
        return group;
    }

    public void setGroup(String group) {
        this.group = group;
    }

    public void run() throws YABuildException, ParserConfigurationException, SAXException,
            IOException, ClassNotFoundException, InterruptedException {
        try {
            Task ann = this.getClass().getAnnotation(Task.class);
            if (ann == null) {
                throw new YABuildException("Task is not marked with @Task annotation ");
            }
            if (!ann.incremental()) {
                cleanTaskDir();
            }
            getTaskDir().mkdirs();
            doBuild();
            setResult(TaskResult.SUCCESS);
        } catch (Throwable t) {
            setResult(TaskResult.FAIL);
            throw t;
        }
    }

    /**
     * Here task processing happens.
     */
    public abstract void doBuild() throws YABuildException, InterruptedException;

    /** Publish a cache hit, including the backing field of a DSL-generated getOutput(). */
    public void reusePreviousOutput() throws IllegalAccessException {
        Field output = FieldUtils.getField(getClass(), "output", true);
        if (output != null && output.isAnnotationPresent(Output.class)
                && !Modifier.isStatic(output.getModifiers()) && !Modifier.isFinal(output.getModifiers())) {
            Object saved = getPreviousState().getOutput();
            if (ClassUtils.isAssignable(saved == null ? null : saved.getClass(), output.getType())) {
                FieldUtils.writeField(output, this, saved, true);
            }
        }
        setResult(TaskResult.UPTODATE);
    }

    public void setResult(TaskResult result) {
        this.result = result;
    }

    public void cleanTaskDir() {
        log.debug("Cleaning task dir: {}", getTaskDir());
        FileUtils.deleteQuietly(getTaskDir());
        getTaskDir().mkdirs();
    }

    /**
     * Task's result after it's execution.
     */
    public TaskResult getResult() {
        return result;
    }

    /**
     * Get directory under task's directory.
     */
    @Override
    public File dir(String fileName) {
        return file(fileName);
    }

    /**
     * Get file under task's directory.
     */
    public File file(String child) {
        return new File(getTaskDir(), child);
    }

    public File getTaskDir() {
        if (parent != null) {
            return parent.dir(getTaskId());
        }

        final File moduleTmpDir = module.dir(Project.MODULE_TMPDIR);
        return new File(moduleTmpDir, getTaskId());
    }

    /**
     * Print message into log output without new line.
     */
    @Override
    public void log(Object... obj) {
        if (parent != null) {
            parent.log("|");
            parent.log(obj);
        } else {
            module.log(" ");
            module.log(obj);
        }
    }

    /**
     * Print message into log output with a new line.
     */
    @Override
    public void logln(Object... obj) {
        // for task-in-task add lines tree
        if (parent != null) {
            parent.log("|");
            parent.logln(obj);
        } else {
            module.log(" ");
            module.logln(obj);
        }
    }

    public PrintStream getPrintStream() {
        if (this.printStream == null) {
            this.printStream = new IndentPrintStream(getParent().getPrintStream(), INDENT);
        }
        return this.printStream;
    }

    public void saveState(Map<String, String> implementationClasses) throws IOException {
        this.implementationClasses = implementationClasses;
        try {
            saveState();
        } finally {
            this.implementationClasses = null;
        }
    }

    /** Save the successful execution's inputs, output and implementation snapshot. */
    public void saveState() throws IOException {
        currentState = new TaskState();

        Task annotation = getClass().getAnnotation(Task.class);
        if (annotation == null) {
            throw new YABuildException("Task is not marked with @Task annotation ");
        }
        currentState.setTaskVersion(annotation.version());
        if (annotation.version() == Task.AUTO_VERSION) {
            currentState.setImplementationStrategy(annotation.strategy().getName());
            currentState.setImplementationClasses(implementationClasses);
        }

        for (Field f : FieldUtils.getFieldsWithAnnotation(getClass(), Input.class)) {
            try {
                Input input = f.getAnnotation(Input.class);
                if (!input.serializable()) {
                    continue;
                }

                final Object value = FieldUtils.readField(f, this, true);
                if (value instanceof Closure) {
                    // skip
                }
//                else if (value instanceof TaskInstance ti) {
//                    currentState.putInput(f.getName(), ti.getTask().getOutput());
//                }
                else {
                    currentState.putInput(f.getName(), value);
                }
            } catch (IllegalAccessException e) {
                throw new IOException(e);
            }
        }

        currentState.putOutput(getOutput());

        final File taskFile = file(Project.TASK_STATE_FILE);
        FileUtils.createParentDirectories(taskFile);

        try (FileOutputStream f = new FileOutputStream(taskFile);
             ObjectOutputStream o = new ObjectOutputStream(f)) {
            o.writeObject(currentState);
            log.debug("Saved state {}", taskFile.getAbsolutePath());
        } catch (IOException e) {
            log.error("failed to save file", e);
            FileUtils.delete(taskFile);
            throw e;
        }
        previousState = null;
    }

    /**
     * deletes after load.
     */
    private TaskState loadState() throws IOException {
        final File stateFile = file(Project.TASK_STATE_FILE);
        if (stateFile.exists()) {
            try (FileInputStream f = new FileInputStream(stateFile);
                 ObjectInputStream o = new ObjectInputStream(f)) {
                return (TaskState) o.readObject();
            } catch (IOException e) {
                log.error("Failed to load file", e);
                throw e;
            } catch (ClassNotFoundException e) {
                log.error("Failed load file", e);
                throw new IOException(e);
            }
        }
        return null;
    }

    public void deleteState() {
        final File stateFile = file(Project.TASK_STATE_FILE);
        if (stateFile.exists()) {
            log.debug("Deleting state file {}", stateFile.getAbsolutePath());
            FileUtils.deleteQuietly(stateFile);
        }
    }

    public TaskState getPreviousState() {
        if (previousState == null) {
            try {
                previousState = loadState();
            } catch (IOException e) {
                log.error("Failed load previous state", e);
                deleteState();
            } finally {
//                if (previousState == null) {
//                    previousState = new TaskState();
//                }
            }
        }
        return previousState;
    }

    public void setParent(TaskParent taskInTask) {
        this.parent = taskInTask;
    }

    public Object callTask(Class<? extends AbstractTask> taskClass) {
        log.debug("Calling task-in-task {}", taskClass);
        return callTask(taskClass, null, null);
    }

    public Object callTask(
            @NamedParams({
                    @NamedParam(value = "taskClass", type = Class.class, required = true)})
            Map<String, Object> input,
            @DelegatesTo(TaskSpec.class) Closure<?> body) {
        final Class<? extends AbstractTask> taskClass = (Class<? extends AbstractTask>) input.get("taskClass");
        return callTask(taskClass, body);
    }

    /**
     * callTask(Task.class, arg: "value") is mapped to this.
     */
    public Object callTask(
            Map<String, Object> input,
            Class<? extends AbstractTask> taskClass) {
        return callTask(taskClass, null, input);
    }


    public Object callTask(
            Class<? extends AbstractTask> taskClass,
            Map<String, Object> input) {
        return callTask(taskClass, null, input);
    }

    public Object callTask(
            Class<? extends AbstractTask> taskClass,
            TaskArgBuilder taskArgBuilder) {
        return callTask(taskClass, null, taskArgBuilder.build());
    }

    public Object callTask(Class<? extends AbstractTask> taskClass, Closure<?> body) {
        return callTask(taskClass, body, null);
    }

    public Object callTask(Class<? extends AbstractTask> taskClass,
                           Closure<?> body,
                           Map<String, Object> properties) {
//        logln("Executing task-in-task: ", taskClass.getSimpleName());
        final TaskInstance ti = new TaskInstance(module, taskClass);
        ti.setTaskName(taskClass.getSimpleName().toLowerCase());

        final Task annotation = taskClass.getAnnotation(Task.class);
        final Class<? extends TaskSpec> specClass = annotation.value();
        TaskSpec taskSpec;
        try {
            taskSpec = specClass.getConstructor(TaskInstance.class).newInstance(ti);
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }

//        final TaskSpec taskSpec = new TaskSpec(ti);
        if (properties != null) {
            taskSpec.getOtherProperties().putAll(properties);
        }
//        taskSpec.setContextModule(module);
        if (body != null) {
            GroovySpec.bindClosure(taskSpec, body);
        }
        ti.setTaskSpec(taskSpec);

        final AbstractTask task = ti.createTask();
        task.setParent(this);

        try {
            getModule().getProject().getTaskExecutor().execTask(task);
        } catch (YABuildException | InterruptedException e) {
            throw new RuntimeException(e);
        }

        return task.getOutput();
    }

    /**
     * Find annotated output field.
     */
    public Object getOutput() {
        if (result == null) {
            // Ensure that task was run before returning result.
            throw new RuntimeException("Can't get output, because task '" + taskName + "' wasn't run!");
        } else if (result == TaskResult.UPTODATE) {
            return getPreviousState().getOutput();
        }

        for (Field f : FieldUtils.getFieldsWithAnnotation(getClass(), Output.class)) {
            try {
                return FieldUtils.readField(f, this, true);
            } catch (IllegalAccessException e) {
                throw new RuntimeException(e);
            }
        }
        log.debug("no outputs in {}, returning null!", taskName);
        logln("Task output is empty, returning null.");
        return null;
    }

    /**
     * Returns relative to `parent` string path.
     */
    protected String relativeToParent(File someDir) {
        return PathUtils.relativeToParent(getTaskDir(), someDir);
    }

    public boolean isAlwaysRun() {
        return false;
    }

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


    public static class TaskArgBuilder {
        Map<String, Object> args = new HashMap<>();
        String arg;

        public TaskArgBuilder() {
        }

        public TaskArgBuilder(String arg) {
            this.arg = arg;
        }

        public TaskArgBuilder input(String key, Object value) {
            args.put(key, value);
            return this;
        }

        /**
         * Don't add input if value is null.
         */
        public TaskArgBuilder optInput(String key, Object value) {
            if (value != null) args.put(key, value);
            return this;
        }

        public TaskArgBuilder field(String argument) {
            arg = argument;
            return this;
        }

        public TaskArgBuilder value(Object value) throws YABuildException {
            if (arg == null) {
                throw new YABuildException("Argument wasn't specified before!");
            }
            args.put(arg, value);
            arg = null;
            return this;
        }

        /**
         * If value null, then value would not be added.
         */
        public TaskArgBuilder optValue(Object value) throws YABuildException {
            if (arg == null) {
                throw new YABuildException("Argument wasn't specified before!");
            }
            if (value != null) {
                args.put(arg, value);
            }
            arg = null;
            return this;
        }

        public Map<String, Object> build() {
            return args;
        }

        public static TaskArgBuilder taskArgs() {
            return new TaskArgBuilder();
        }
    }

    public static TaskArgBuilder field(String argument) {
        return new TaskArgBuilder(argument);
    }

    /**
     * @return all dependencies combined into List.
     */
    public List<Object> taskDeps() {
        final ArrayList<Object> objects = new ArrayList<>();

        for (AbstractTask task : getDepends()) {
            final Object output = task.getOutput();
            if (output instanceof Collection col) {
                objects.addAll(col);
            } else {
                objects.add(output);
            }
        }

        return objects;
    }

    public static List<Product> expandProducts(Object... objects) throws YABuildException {
        return ProductUtils.expand(objects);
    }
}
