package com.github.kostyasha.yabuild.api.io.field.change

open class MapFieldChange : EqualsFieldChange {
    override fun isAllowedType(newValue: Any?): Boolean {
        return newValue is MutableMap<*, *>
    }
}
