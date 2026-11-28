package com.github.kostyasha.yabuild.api.io

import com.github.kostyasha.yabuild.api.TaskParent
import java.io.File
import java.io.Serial
import java.io.Serializable

open class DirectoryProvider(parent: TaskParent, dir: String) : InputProvider<File>, Serializable {
    @Transient
    private val parent: TaskParent?
    private val dir: String

    init {
        this.parent = parent
        this.dir = dir
    }

    internal val savedPath: String get() = dir

    override fun get(): File? {
        return checkNotNull(parent).dir(dir)
    }

    open fun isChanged(compare: DirectoryProvider): Boolean {
        val otherParent = compare.parent
        if (otherParent != null && parent?.getFullPath() != otherParent.getFullPath()
            || dir != compare.dir
        ) {
            return true
        }
        return false
    }

    companion object {
        @Serial
        private const val serialVersionUID = 1L
    }
}
