package com.github.kostyasha.yabuild.api.io.field

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.ChangeStatus
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.lang.reflect.Field

interface FieldsProcessor {
    /**
     * Find whether field was changed or not.
     */
    @Throws(YABuildException::class)
    fun processField(field: Field, optional: Boolean, ignoreChangeStatus: Boolean, task: AbstractTask): ChangeStatus

    @Throws(YABuildException::class)
    fun processFields(task: AbstractTask): ChangeStatus

    /** Collect rebuild reasons when the caller requests them.  */
    @Throws(YABuildException::class)
    fun processFields(task: AbstractTask, reasons: MutableList<String>?): ChangeStatus {
        return processFields(task)
    }
}
