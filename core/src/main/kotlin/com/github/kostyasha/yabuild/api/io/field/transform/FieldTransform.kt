package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Extension
import com.github.kostyasha.yabuild.exceptions.YABuildException

/**
 * Allows transform task inputs into task expected type objects.
 */
@Extension
interface FieldTransform<T> {
    fun canTransform(from: Any?, to: Class<*>): Boolean

    @Throws(YABuildException::class)
    fun transform(task: AbstractTask, from: Any): T?
}
