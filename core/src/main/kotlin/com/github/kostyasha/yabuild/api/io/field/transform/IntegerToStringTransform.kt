package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.exceptions.YABuildException

open class IntegerToStringTransform : FieldTransform<String> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is Int && to == String::class.java
    }

    @Throws(YABuildException::class)
    override fun transform(task: AbstractTask, obj: Any): String {
        return (obj as Int).toString()
    }
}
