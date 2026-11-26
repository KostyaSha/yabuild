package com.github.kostyasha.yabuild.utils

import java.io.File

open class PathUtils {
    companion object {
        @JvmStatic
        fun relativeToParent(parent: File, child: File): String {
            val basePath = parent.toPath()
            val pathRelative = basePath.relativize(child.toPath())
            return pathRelative.toString()
        }
    }
}
