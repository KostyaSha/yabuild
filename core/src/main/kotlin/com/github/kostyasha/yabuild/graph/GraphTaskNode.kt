package com.github.kostyasha.yabuild.graph

import com.github.kostyasha.yabuild.utils.TaskPathResolver
import java.util.Objects

/**
 * For graph nodes we need unique task ids.
 * It's fullpath = project path + task name.
 */
open class GraphTaskNode(open val modulePath: String?, open val taskName: String?) {
    open val fullPath: String
        get() = modulePath + ":" + taskName

    override fun toString(): String {
        val sb = StringBuilder("TaskVertex{")
        sb.append("taskName='").append(taskName).append('\'')
        sb.append(", modulePath='").append(modulePath).append('\'')
        sb.append('}')
        return sb.toString()
    }

    override fun equals(`object`: Any?): Boolean {
        if (this === `object`) return true
        if (`object` == null || javaClass != `object`.javaClass) return false
        val vertex = `object` as GraphTaskNode
        return taskName == vertex.taskName && modulePath == vertex.modulePath
    }

    override fun hashCode(): Int {
        return Objects.hash(taskName, modulePath)
    }

    companion object {
        @JvmStatic
        fun newTaskDescriptor(modulePath: String?, taskName: String?): GraphTaskNode {
            return GraphTaskNode(modulePath, taskName)
        }

        @JvmStatic
        fun newTaskVertexdepends(modulePath: String?, depends: String): GraphTaskNode {
            if (depends.contains(":")) {
                return TaskPathResolver.fromTaskPath(depends)
            }

            // then we depend on itself project task
            return GraphTaskNode(modulePath, depends)
        }
    }
}
