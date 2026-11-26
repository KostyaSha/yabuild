package com.github.kostyasha.yabuild.build

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.field.FieldsProcessor
import com.github.kostyasha.yabuild.exceptions.TaskFailure

abstract class TaskExecutor(fieldsProcessor: FieldsProcessor) {
    @JvmField
    protected val fieldsProcessor: FieldsProcessor

    init {
        this.fieldsProcessor = fieldsProcessor
    }

    @Throws(TaskFailure::class, InterruptedException::class)
    abstract fun execTask(task: AbstractTask)
}
