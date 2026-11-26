package com.github.kostyasha.yabuild.api

import java.io.File
import java.io.PrintStream

/**
 * All methods required to run task from module or under other task.
 */
interface TaskParent {
    /**
     * Parent which holds this object.
     */
    fun getParent(): TaskParent?

    /**
     * Log without new line.
     */
    fun log(vararg strings: Any?)

    /**
     * Log with a new line in the end.
     */
    fun logln(vararg strings: Any?)

    /**
     * Log output stream. I.e. for passing to child process execution.
     */
    fun getPrintStream(): PrintStream

    /**
     *
     */
    fun file(fileName: String): File

    /**
     * File under this hierarchy element dir.
     */
    fun dir(fileName: String): File

    fun getPath(): String

    /**
     * Full task path including all parents upto Project root.
     */
    fun getFullPath(): String

    fun resolveTaskId(task: AbstractTask, id: String?): String
}
