package com.github.kostyasha.yabuild.api.io.field.change

import com.github.kostyasha.yabuild.api.ChangeStatus
import com.github.kostyasha.yabuild.dsl.ScriptActions
import com.github.kostyasha.yabuild.exceptions.YABuildException

open class ClosureFieldChange : FieldChange {
    @Throws(YABuildException::class)
    override fun processChange(newValue: Any?, oldValue: Any?, fieldName: String?): ChangeStatus? {
        if (!ScriptActions.supports(newValue)) {
            return null
        }
        // always changed because we need process closure internals
        return ChangeStatus.ALWAYSRUN
    }
}
