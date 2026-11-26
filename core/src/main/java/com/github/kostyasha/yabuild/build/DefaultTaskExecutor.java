package com.github.kostyasha.yabuild.build;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.logging.BuildEvent;
import com.github.kostyasha.yabuild.logging.BuildLogger;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.api.TaskState;
import com.github.kostyasha.yabuild.api.TaskVersionStrategy;
import com.github.kostyasha.yabuild.api.io.field.FieldsInitializer;
import com.github.kostyasha.yabuild.api.io.field.FieldsProcessor;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.exceptions.TaskFailure;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Set;
import java.util.TreeSet;
import java.util.List;
import java.util.Map;

public class DefaultTaskExecutor extends TaskExecutor {
    private static final Logger log = LoggerFactory.getLogger(DefaultTaskExecutor.class);

    public DefaultTaskExecutor(FieldsProcessor fieldsProcessor) {
        super(fieldsProcessor);
    }

    private final Map<Class<? extends TaskVersionStrategy>, TaskVersionStrategy> strategies = new HashMap<>();

    private synchronized TaskVersionStrategy strategyFor(Class<? extends TaskVersionStrategy> type) {
        return strategies.computeIfAbsent(type, strategy -> {
            try {
                return strategy.getConstructor().newInstance();
            } catch (ReflectiveOperationException e) {
                throw new YABuildException("Cannot construct task version strategy " + strategy.getName(), e);
            }
        });
    }

    private boolean explain;

    public void setExplain(boolean explain) {
        this.explain = explain;
    }

    @Override
    public void execTask(AbstractTask task) throws TaskFailure, InterruptedException {
        BuildLogger output = task.getModule().getProject().getBuildLogger();
        String path = task.getFullPath();
        final FieldsInitializer fieldsInitializer = task.getModule().getProject().getFieldsInitializer();

        Task annotation = task.getClass().getAnnotation(Task.class);
        if (annotation == null) {
            throw new YABuildException("Task annotation annotation not found");
        }

        try {
            // Only before task execution when all dependencies are built.
            if (!task.isInTask()) task.progress("Checking inputs");
            fieldsInitializer.initializeFields(task);
            path = task.getFullPath();
            // we don't need otherProperties anymore
            task.clearOtherProperties();

            // resolve unique id  under parent
            task.getTaskId();

            // now we can compare previous run and new run.
            List<String> reasons = explain ? new ArrayList<>() : null;
            ChangeStatus changeStatus = explain
                    ? fieldsProcessor.processFields(task, reasons)
                    : fieldsProcessor.processFields(task);

            TaskState previousState = task.getPreviousState();
            int version = annotation.version();
            boolean automatic = version == Task.AUTO_VERSION;
            Map<String, String> implementation = null;
            TaskVersionStrategy strategy = automatic ? strategyFor(annotation.strategy()) : null;
            if (automatic) {
                try {
                    synchronized (strategy) {
                        implementation = Map.copyOf(strategy.snapshot(task));
                    }
                } catch (IOException e) {
                    // A custom loader may execute generated classes without exposing their bytes.
                    if (explain) reasons.add("Implementation checksum unavailable: " + e.getMessage());
                    log.debug("Could not fingerprint task implementation", e);
                }
            }

            if (previousState == null || previousState.getTaskVersion() == null) {
                changeStatus = ChangeStatus.NEW;
                if (explain) {
                    reasons.add(previousState == null ? "No saved task state." : "Saved state has no task version.");
                }
            } else {
                int previousVersion = previousState.getTaskVersion();
                // Older automatic snapshots stored a numeric version alongside their checksums.
                boolean wasAutomatic = previousVersion == Task.AUTO_VERSION || previousState.getImplementationClasses() != null;
                boolean changed;
                if (automatic != wasAutomatic) {
                    changed = true;
                    if (explain) reasons.add(automatic ? "Switched to automatic implementation tracking."
                            : "Switched to manual task version " + version + ".");
                } else if (automatic) {
                    changed = automaticVersionChanged(previousState, strategy, implementation, reasons);
                } else {
                    changed = previousVersion != version;
                    if (changed) {
                        String message = "Task version changed from " + previousVersion + " to " + version + ".";
                        if (explain) reasons.add(message);
                        else task.logln(message);
                    }
                }
                if (changed && changeStatus.level > ChangeStatus.CHANGED.level) changeStatus = ChangeStatus.CHANGED;
            }

            if (task.isAlwaysRun()) {
                changeStatus = ChangeStatus.ALWAYSRUN;
                if (explain) reasons.add("Task is configured to always run.");
            }

            task.progress(task.getTaskId() + " " + changeStatus.text);

            if (explain) {
                if (changeStatus.level >= ChangeStatus.UPTODATE.level) {
                    reasons.add("Inputs and recorded output are up to date.");
                }
                for (String reason : reasons) {
                    task.logln("  ", reason);
                }
            }

            if (changeStatus.level < ChangeStatus.UPTODATE.level) {
                // delete task dir
//                task.cleanTaskDir();
                // delete only when we do build
                task.deleteState();
                task.run();
                try {
                    task.saveState(implementation);
                } catch (IOException ex) {
                    log.error("Failed to save task state", ex);
                    throw ex;
                }
            } else {
                log.debug("Skipping task build.");
                // skip building
                task.reusePreviousOutput();
            }
        } catch (Throwable t) {
            task.setResult(TaskResult.FAIL);
            task.deleteState();
            output.emit(new BuildEvent.Message(path, "Failed: " + t));
            log.error("Failed build", t);
            throw new TaskFailure(t);
        } finally {
            task.getPrintStream().flush();
            output.emit(new BuildEvent.Finished(path, task.getResult()));
        }
    }

    private static boolean automaticVersionChanged(TaskState previous, TaskVersionStrategy strategy,
                                                   Map<String, String> implementation, List<String> reasons) {
        String previousStrategy = previous.getImplementationStrategy();
        if (previousStrategy == null) previousStrategy = ImplementationClasses.class.getName();
        String currentStrategy = strategy.getClass().getName();
        if (!currentStrategy.equals(previousStrategy)) {
            if (reasons != null) {
                reasons.add("Implementation strategy changed from " + previousStrategy + " to " + currentStrategy + ".");
            }
            return true;
        }
        return implementation == null || fingerprintsChanged(strategy.inputLabel(), previous.getImplementationClasses(),
                implementation, reasons);
    }

    private static boolean fingerprintsChanged(String label, Map<String, String> previous, Map<String, String> current, List<String> reasons) {
        if (previous == null) {
            if (reasons != null) reasons.add("No saved " + label.toLowerCase(java.util.Locale.ROOT) + " checksums.");
            return true;
        }
        if (previous.equals(current)) return false;
        if (reasons != null) {
            Set<String> names = new TreeSet<>(previous.keySet());
            names.addAll(current.keySet());
            for (String name : names) {
                String reason;
                if (!previous.containsKey(name)) reason = "added";
                else if (!current.containsKey(name)) reason = "removed";
                else if (!current.get(name).equals(previous.get(name))) reason = "checksum changed";
                else continue;
                reasons.add(label + " '" + name + "': " + reason + ".");
            }
        }
        return true;
    }
}
