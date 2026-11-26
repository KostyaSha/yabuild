package com.github.kostyasha.yabuild.build;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.TaskParent;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.api.TaskState;
import com.github.kostyasha.yabuild.api.io.field.FieldsInitializer;
import com.github.kostyasha.yabuild.api.io.field.FieldsProcessor;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.exceptions.TaskFailure;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static com.diogonunes.jcolor.Ansi.colorize;
import static com.diogonunes.jcolor.Attribute.BLUE_TEXT;
import static com.diogonunes.jcolor.Attribute.BOLD;
import static com.diogonunes.jcolor.Attribute.GREEN_TEXT;

public class DefaultTaskExecutor extends TaskExecutor {
    private static final Logger log = LoggerFactory.getLogger(DefaultTaskExecutor.class);

    public DefaultTaskExecutor(FieldsProcessor fieldsProcessor) {
        super(fieldsProcessor);
    }

    private boolean logging = true;
    private boolean explain;

    public void setExplain(boolean explain) {
        this.explain = explain;
    }

    @Override
    public void execTask(AbstractTask task) throws TaskFailure, InterruptedException {
        final TaskParent parent = task.getParent();
        final FieldsInitializer fieldsInitializer = task.getModule().getProject().getFieldsInitializer();

//        if (log.isWarnEnabled()) parent.logln();
        Task annotation = task.getClass().getAnnotation(Task.class);
        if (annotation == null) {
            throw new YABuildException("Task annotation annotation not found");
        }

        try {
            // Only before task execution when all dependencies are built.
            fieldsInitializer.initializeFields(task);
            // we don't need otherProperties anymore
            task.clearOtherProperties();

            // resolve unique id  under parent
            task.getTaskId();

//            if (logging) {
//                String logLine = colorize("> Executing ", BOLD()) + colorize(task.getFullPath(), BOLD(), BLUE_TEXT()) + " " + task.getTaskId();
//                parent.logln(logLine);
////                parent.log(colorize("> Executing ", BOLD()));
////                parent.log(colorize(task.getFullPath(), BOLD(), BLUE_TEXT()));
////                parent.log(" ", task.getTaskId());
//            }

            // now we can compare previous run and new run.
            List<String> reasons = explain ? new ArrayList<>() : null;
            ChangeStatus changeStatus = explain
                    ? fieldsProcessor.processFields(task, reasons)
                    : fieldsProcessor.processFields(task);

            TaskState previousState = task.getPreviousState();
            if (previousState == null || previousState.getTaskVersion() == null) {
                changeStatus = ChangeStatus.NEW;
                if (explain) {
                    reasons.add(previousState == null ? "No saved task state." : "Saved state has no task version.");
                }
            } else if (previousState.getTaskVersion() != annotation.version()) {
                changeStatus = ChangeStatus.CHANGED;
                if (explain) {
                    reasons.add("Task version changed from " + previousState.getTaskVersion() + " to " + annotation.version() + ".");
                } else {
                    task.log("Task version changed old: ", previousState.getTaskVersion(), " new: ", annotation.version());
                }
            }

            if (task.isAlwaysRun()) {
                changeStatus = ChangeStatus.ALWAYSRUN;
                if (explain) reasons.add("Task is configured to always run.");
            }

            if (logging) {
                String logLine = colorize("> Executing ", BOLD())
                                 + colorize(task.getFullPath(), BOLD(), BLUE_TEXT())
                                 + " "
                                 + task.getTaskId()
                                 + " "
                                 + colorize(changeStatus.text, BOLD(), GREEN_TEXT());
                parent.logln(logLine);
//                task.logln(colorize(changeStatus.text, BOLD(), GREEN_TEXT()));
            }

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
                    task.saveState();
                } catch (IOException ex) {
                    log.error("Failed to save task state", ex);
                    throw ex;
                }
            } else {
                log.debug("Skipping task build.");
                // skip building
                task.setResult(TaskResult.UPTODATE);
            }
        } catch (Throwable t) {
            log.error("Failed build", t);
            task.setResult(TaskResult.FAIL);
            task.deleteState();
            throw new TaskFailure(t);
        }
    }
}
