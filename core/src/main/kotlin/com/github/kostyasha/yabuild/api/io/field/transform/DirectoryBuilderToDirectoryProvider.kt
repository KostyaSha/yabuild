package com.github.kostyasha.yabuild.api.io.field.transform

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.DirectoryBuilder
import com.github.kostyasha.yabuild.api.io.DirectoryProvider
import com.github.kostyasha.yabuild.exceptions.YABuildException

open class DirectoryBuilderToDirectoryProvider : FieldTransform<DirectoryProvider> {
    override fun canTransform(from: Any?, to: Class<*>): Boolean {
        return from is DirectoryBuilder && DirectoryProvider::class.java == to
    }

    @Throws(YABuildException::class)
    override fun transform(task: AbstractTask, obj: Any): DirectoryProvider? {
        val directoryBuilder = obj as DirectoryBuilder

        return directoryBuilder.get()
    }
}
