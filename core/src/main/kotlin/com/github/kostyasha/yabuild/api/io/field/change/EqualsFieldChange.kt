package com.github.kostyasha.yabuild.api.io.field.change

import com.github.kostyasha.yabuild.api.ChangeStatus
import com.github.kostyasha.yabuild.exceptions.YABuildException

interface EqualsFieldChange : FieldChange {
    //    @Override
    //    public boolean isAcceptable(Object target) {
    //        return (target instanceof EqualsInputProvider<> ||
    //                target.getClass().getAnnotation(com.github.kostyasha.yabuild.api.io.field.change.annotation.EqualsFieldChange.class) != null);
    //    }
    fun isAllowedType(newValue: Any?): Boolean

    //    default boolean isAllowedType(Object newValue) {
    //        if (!(newValue instanceof EqualsInputProvider<> ||
    //              newValue.getClass().getAnnotation(com.github.kostyasha.yabuild.api.io.field.change.annotation.EqualsFieldChange.class) != null)) {
    //            return false;
    //        }
    //        return true;
    //    }
    @Throws(YABuildException::class)
    override fun processChange(
        newValue: Any?,
        oldValue: Any?,
        fieldName: String?
    ): ChangeStatus? {
        if (!isAllowedType(newValue)) {
            return null
        }

        if (oldValue == null) {
            return ChangeStatus.NEW
        }

        // old and new a allowed to be compared with .equals()
        if (oldValue != newValue) {
            return ChangeStatus.CHANGED
        }
        return ChangeStatus.UPTODATE
    }
}
