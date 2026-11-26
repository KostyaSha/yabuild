package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.StringProvider

open class StringProviderToStringTransform : FieldTransform<String> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is StringProvider && to == String::class.java
    }

    override fun transform(task: AbstractTask, stringProvider: Any): String? {
        return (stringProvider as StringProvider).get()
    }
}
