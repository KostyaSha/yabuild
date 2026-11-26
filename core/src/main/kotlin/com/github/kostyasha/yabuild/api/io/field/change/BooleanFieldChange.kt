package com.github.kostyasha.yabuild.api.io.field.change

/**
 * We can't mark Boolean with @EqualsFieldChange.
 * TODO replace with BooleanProvider.
 */
open class BooleanFieldChange : EqualsFieldChange {
    override fun isAllowedType(newValue: Any?): Boolean {
        return newValue is Boolean
    }
}
