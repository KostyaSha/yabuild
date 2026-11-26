package com.github.kostyasha.yabuild.build

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.field.FieldsProcessor
import com.github.kostyasha.yabuild.exceptions.TaskFailure
import com.github.kostyasha.yabuild.exceptions.TaskInputException
import com.github.kostyasha.yabuild.exceptions.taskInputCause
import com.github.kostyasha.yabuild.logging.BuildEvent
import org.apache.commons.lang3.exception.ExceptionUtils

abstract class TaskExecutor(fieldsProcessor: FieldsProcessor) {
    @JvmField
    protected val fieldsProcessor: FieldsProcessor

    init {
        this.fieldsProcessor = fieldsProcessor
    }

    @Throws(TaskFailure::class, InterruptedException::class)
    abstract fun execTask(task: AbstractTask)
}

internal fun AbstractTask.failureMessage(error: Throwable, operation: String = "Failed"): BuildEvent.Message {
    error.taskInputCause()?.let { return it.failureEvent() }
    val location = declaration?.let { " (declared at $it)" }.orEmpty()
    val cause = ExceptionUtils.getRootCause(error) ?: error
    return BuildEvent.Message(getFullPath(), "$operation$location: $cause", isError = true, declaration = declaration)
}

internal fun TaskInputException.failureEvent(): BuildEvent.Message {
    val location = declaration?.let { " (declared at $it)" }.orEmpty()
    return BuildEvent.Message(taskPath, "Failed$location: $diagnostic", isError = true, declaration = declaration)
}
