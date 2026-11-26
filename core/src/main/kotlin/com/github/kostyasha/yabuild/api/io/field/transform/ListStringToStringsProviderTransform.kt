package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.StringsProvider
import com.github.kostyasha.yabuild.exceptions.YABuildException

open class ListStringToStringsProviderTransform : FieldTransform<StringsProvider> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        if (to != StringsProvider::class.java) {
            return false
        }

        if (from is MutableList<*>) {
            for (o in from) {
                if (o !is String) {
                    return false
                }
            }
        } else {
            return false
        }
        return true
    }

    @Throws(YABuildException::class)
    override fun transform(task: AbstractTask, obj: Any): StringsProvider {
        val strings = obj as MutableList<String>?
        return StringsProvider.newStringsProvider(strings)
    }
}
