package com.github.kostyasha.yabuild.api.io.field

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.ChangeStatus
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.io.field.change.FieldChange
import com.github.kostyasha.yabuild.exceptions.inputFailure
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.lang.reflect.Field
import java.util.function.Consumer
import org.apache.commons.lang3.reflect.FieldUtils
import org.slf4j.Logger
import org.slf4j.LoggerFactory

open class SequientialFieldsProcessor(fieldChanges: MutableSet<FieldChange>) : FieldsProcessor {
    val fieldChanges: MutableSet<FieldChange>

    init {
        this.fieldChanges = fieldChanges
        //        fieldChanges = new ArrayList<>();
//        for (Class<FieldChange> fieldChangeCl : ClassUtils.findImplementingClasses(FieldChange.class)) {
//            try {
//                fieldChanges.add(fieldChangeCl.getDeclaredConstructor().newInstance());
//            } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
//                     NoSuchMethodException e) {
//                throw new RuntimeException(e);
//            }
//        }
    }

    @Throws(YABuildException::class)
    override fun processField(
        field: Field,
        optional: Boolean,
        ignoreChangeStatus: Boolean,
        task: AbstractTask
    ): ChangeStatus {
        return processField(field, optional, ignoreChangeStatus, task, null)
    }

    private fun processField(
        field: Field, optional: Boolean, ignoreChangeStatus: Boolean,
        task: AbstractTask, explain: Consumer<String>?
    ): ChangeStatus {
        val fieldName = field.getName()
        val fieldObject: Any?
        try {
            fieldObject = FieldUtils.readField(field, task, true)
        } catch (e: IllegalAccessException) {
            throw task.inputFailure(field, null, "Could not read the input", e)
        }
        val previousState = task.getPreviousState()
        var oldValue: Any? = null
        if (previousState != null) {
            oldValue = previousState.getInput(fieldName)
        }
        // uninitalised field
        if (fieldObject == null) {
            if (!optional) throw task.inputFailure(field, null, "Required input was not set")
            if (ignoreChangeStatus) {
                return ChangeStatus.IGNORE
            }

            if (oldValue == null) {
                return ChangeStatus.UPTODATE
            } else {
                if (explain != null) explain.accept("value was cleared")
                return ChangeStatus.CHANGED
            }
        }

        return try {
            getChangeStatus(fieldObject, oldValue, fieldName, explain)
        } catch (e: Exception) {
            throw task.inputFailure(field, fieldObject, "Could not check the input", e)
        }
    }

    @Throws(YABuildException::class)
    private fun getChangeStatus(
        fieldObject: Any,
        oldValue: Any?,
        fieldName: String?, explain: Consumer<String>?
    ): ChangeStatus {
        if (fieldObject is FieldChange) {
            val changeStatus = fieldObject.processChange(fieldObject, oldValue, fieldName, explain)
            if (changeStatus != null) {
                return changeStatus
            }
        }

        for (fieldChange in fieldChanges) {
            val changeStatus = fieldChange.processChange(fieldObject, oldValue, fieldName, explain)
            if (changeStatus != null) {
                return changeStatus
            }
        }

        throw IllegalStateException("Field '" + fieldName + "' unknown FieldChange type: '" + fieldObject.javaClass.getName() + "'!")
    }

    @Throws(YABuildException::class)
    override fun processFields(task: AbstractTask): ChangeStatus {
        return processFields(task, null)
    }

    @Throws(YABuildException::class)
    override fun processFields(task: AbstractTask, reasons: MutableList<String>?): ChangeStatus {
        val previousState = task.getPreviousState()
        val report = reasons != null && previousState != null
        val taskClass: Class<out AbstractTask> = task.javaClass
        var changeStatus = ChangeStatus.NOINPUT
        val inputs = FieldUtils.getFieldsListWithAnnotation(taskClass, Input::class.java)
        for (field in inputs) {
            val annotation = field.getAnnotation<Input>(Input::class.java)
            val optional = !annotation.required
            val ignoreChangeStatus = annotation.ignoreChangeStatus
            val before = if (report) reasons.size else 0
            val name = field.getName()
            val details: Consumer<String>? = if (report && annotation.serializable && !ignoreChangeStatus)
                Consumer { detail: String? -> reasons!!.add("Input '" + name + "': " + detail + ".") }
            else
            null
            val status = processField(field, optional, ignoreChangeStatus, task, details)
            if (report && reasons.size == before && status.level < ChangeStatus.UPTODATE.level) {
                val reason = when (status) {
                    ChangeStatus.ALWAYSRUN -> "requires execution on every build"
                    ChangeStatus.NEW -> "has no previous value"
                    else -> "value changed"
                }
                reasons.add("Input '" + name + "': " + reason + ".")
            }
            log.debug("Field '{}' change status: '{}'", field.getName(), status.text)
            if (status.level < changeStatus.level) {
                log.debug("Field '{}' changed task status to '{}'", field.getName(), status.text)
                changeStatus = status
            }
        }

        var outputChangeStatus = ChangeStatus.NEW
        if (previousState != null) {
            outputChangeStatus =
                previousState.getOutputChangeStatus(if (reasons == null) null else Consumer { e: String? ->
                    reasons.add(e!!)
                })
        }
        if (outputChangeStatus.level < changeStatus.level) {
            log.debug("@Output changed task status to '{}'", outputChangeStatus.text)
            changeStatus = outputChangeStatus
        }

        return changeStatus
    }

    companion object {
        private val log: Logger = LoggerFactory.getLogger(SequientialFieldsProcessor::class.java)
    }
}
