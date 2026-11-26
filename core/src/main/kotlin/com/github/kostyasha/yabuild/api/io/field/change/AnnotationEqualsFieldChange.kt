package com.github.kostyasha.yabuild.api.io.field.change

import com.github.kostyasha.yabuild.api.io.field.change.annotation.EqualsFieldChange

open class AnnotationEqualsFieldChange : com.github.kostyasha.yabuild.api.io.field.change.EqualsFieldChange {
    override fun isAllowedType(newValue: Any?): Boolean {
        return newValue?.javaClass
            ?.getAnnotation<EqualsFieldChange>(EqualsFieldChange::class.java) != null
    }
}
