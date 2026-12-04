package com.github.kostyasha.yabuild.api

import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.utils.TaskPathResolver

open class TaskPath(open val taskName: String?, open val path: String?) {
    constructor(taskParent: TaskParent, taskName: String?) : this(taskName, taskParent.getFullPath())

    open val isAbsolute: Boolean
        get() = path!!.startsWith(prefix)

    open val isPathMissing: Boolean
        get() = path == null || path!!.isEmpty()

    open val fullPath: String
        get() = path + ":" + taskName

    val prefix: String get() = "//"
    val separator: String get() = "/"

    companion object {

        @JvmStatic
        fun parse(context: TaskParent, ref: String): TaskPath {
            val parsedRef: TaskPath = parse(ref, true)
            val combinedPath: String?
            if (parsedRef.path == null) {
                // we can't combine wrong path
                combinedPath = null
            } else if (parsedRef.path!!.isEmpty()) {
                combinedPath = context.getFullPath()
            } else if (parsedRef.isAbsolute) {
                combinedPath = TaskPathResolver.normalizePath(parsedRef.path)?.let { path ->
                    (context as? Module)?.project?.qualifyModulePath(path) ?: path
                }
            } else {
                combinedPath = TaskPathResolver.normalizePath(context.getFullPath() + "/" + parsedRef.path)
            }

            return TaskPath(parsedRef.taskName, combinedPath)
        }

        /**
         *
         * @param ref string to parse
         * @param keepOriginalPath if false, then path jumps overhead become null
         */
        /**
         * - "blabla" => path = "", task name = blabla.
         *
         * @param ref task name or path with a taskname.
         */
        @JvmOverloads
        @JvmStatic
        fun parse(ref: String, keepOriginalPath: Boolean = false): TaskPath {
            val refTaskName: String?
            var refPath: String? = ""

            val split: Array<String> = java.util.regex.Pattern.compile(":").split(ref)
            if (split.size == 1) {
                // then it task
                refTaskName = split[0]
            } else if (split.size == 2) {
                if (keepOriginalPath) {
                    refPath = split[0]
                } else {
                    refPath = TaskPathResolver.normalizePath(split[0])
                }
                refTaskName = split[1]
            } else {
                throw IllegalArgumentException("Unknown reference : " + ref)
            }

            return TaskPath(refTaskName, refPath)
        }
    }
}
