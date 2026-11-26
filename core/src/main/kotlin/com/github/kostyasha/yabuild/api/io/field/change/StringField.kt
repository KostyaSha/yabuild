package com.github.kostyasha.yabuild.api.io.field.change

/**
 * TODO replace with StringProvider
 */
open class StringField : EqualsFieldChange {
    override fun isAllowedType(newValue: Any?): Boolean {
        return newValue is String
    }
}
