package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.StringsProvider

open class StringToStringsProviderTransform : FieldTransform<StringsProvider> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is String && to == StringsProvider::class.java
    }

    override fun transform(task: AbstractTask, obj: Any): StringsProvider {
        return StringsProvider.newStringsProvider(obj as String?)
    }
}
