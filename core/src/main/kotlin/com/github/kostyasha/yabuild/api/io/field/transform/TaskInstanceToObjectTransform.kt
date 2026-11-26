package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.TaskInstance

open class TaskInstanceToObjectTransform : FieldTransform<Any?> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is TaskInstance && Any::class.java.isAssignableFrom(to)
    }

    override fun transform(task: AbstractTask, taskInstance: Any): Any? {
        return (taskInstance as TaskInstance).task.output
    }
}
