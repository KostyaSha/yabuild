package com.github.kostyasha.yabuild.api.io.field.change

import com.github.kostyasha.yabuild.api.ChangeStatus
import com.github.kostyasha.yabuild.api.io.StringProvider
import com.github.kostyasha.yabuild.exceptions.YABuildException

open class StringProviderFieldChange : FieldChange {
    //    @Override
    //    public boolean isAcceptable(Object target) {
    //        return target instanceof StringProvider;
    //    }
    @Throws(YABuildException::class)
    override fun processChange(newValue: Any?, oldValue: Any?, fieldName: String?): ChangeStatus? {
        if (newValue !is StringProvider) {
            return null
        }
        newValue.setOldValue(oldValue)
        return newValue.compareToOld(oldValue)
    }
}
