package com.github.kostyasha.yabuild.api.io.field.change

import com.github.kostyasha.yabuild.api.ChangeStatus
import com.github.kostyasha.yabuild.api.io.DirectoryProvider
import com.github.kostyasha.yabuild.exceptions.YABuildException

open class DirectoryProviderFieldChange : FieldChange {
    //    @Override
    //    public boolean isAcceptable(Object target) {
    //        return target instanceof DirectoryProvider;
    //    }
    @Throws(YABuildException::class)
    override fun processChange(newValue: Any?, oldValue: Any?, fieldName: String?): ChangeStatus? {
        if (newValue !is DirectoryProvider) {
            return null
        }

        if (oldValue == null) {
            return ChangeStatus.NEW
        } else if (oldValue is DirectoryProvider) {
            if (newValue.isChanged(oldValue)) {
                return ChangeStatus.CHANGED
            } else {
                return ChangeStatus.UPTODATE
            }
        }
        throw IllegalStateException("Unmatched class: " + newValue + " for : '" + fieldName + "'")
    }
}
