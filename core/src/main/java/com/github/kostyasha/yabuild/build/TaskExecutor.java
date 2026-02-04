package com.github.kostyasha.yabuild.build;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.field.FieldsProcessor;
import com.github.kostyasha.yabuild.exceptions.TaskFailure;

public abstract class TaskExecutor {
    protected final FieldsProcessor fieldsProcessor;

    public TaskExecutor(FieldsProcessor fieldsProcessor){
        this.fieldsProcessor = fieldsProcessor;
    }
    public abstract void execTask(AbstractTask task) throws TaskFailure, InterruptedException;
}
