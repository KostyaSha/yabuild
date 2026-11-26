package com.github.kostyasha.yabuild.api.io.field

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.io.field.FieldsInitializer.InputPreparation
import com.github.kostyasha.yabuild.exceptions.YABuildException

interface FieldsInitializer {
    /** One configured field that can be bound once its own producers have finished.  */
    data class InputPreparation(
        @get:JvmName("fieldName") val fieldName: String,
        @get:JvmName("producers") val producers: List<TaskInstance>,
        @get:JvmName("bind") val bind: Runnable
    )

    /** Other fields are initialized by the executor after all task dependencies finish.  */
    fun planEarlyInputs(task: AbstractTask): MutableList<InputPreparation> {
        return mutableListOf<InputPreparation>()
    }

    @Throws(YABuildException::class)
    fun initializeFields(task: AbstractTask)
}
