package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.StringProvider

open class StringToStringProviderTransform : FieldTransform<StringProvider> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is String && to == StringProvider::class.java
    }

    override fun transform(task: AbstractTask, obj: Any): StringProvider {
        return StringProvider.newStringProvider(obj as String?)
    }
}
