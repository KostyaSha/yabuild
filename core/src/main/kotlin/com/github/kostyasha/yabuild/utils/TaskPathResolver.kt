package com.github.kostyasha.yabuild.utils

import com.github.kostyasha.yabuild.api.TaskParent
import com.github.kostyasha.yabuild.api.TaskPath
import com.github.kostyasha.yabuild.graph.GraphTaskNode
import java.nio.file.Path
import java.nio.file.Paths
import org.apache.commons.io.FilenameUtils
import org.apache.commons.lang3.RegExUtils
import org.apache.commons.lang3.StringUtils

object TaskPathResolver {
    /**
     * For graph we need module name and task name,
     * but this Pair is also useful in other places;
     */
    @JvmStatic
    fun fromTaskPath(taskPath: String): GraphTaskNode {
        val split: Array<String> = java.util.regex.Pattern.compile(":").split(taskPath)
        check(split.size != 1) { "Wrong taskPath: " + taskPath }
        return GraphTaskNode(split[0], split[1])
    }

    /**
     * @param taskParent which belong task.
     * @param reference  path written in this module.
     */
    @JvmStatic
    fun resolveFullPath(taskParent: TaskParent, reference: String): String? {
        val parse: TaskPath = TaskPath.parse(taskParent, reference)

        //        final String moduleRefAsUnix = taskParent.fullPath.substring(1);
//        Path.of(moduleRefAsUnix);
        return parse.fullPath
    }

    /**
     * Expand "../", "./" references in a string.
     * Removes trailing "/".
     *
     * @return null if path resolved higher than root.
     */
    @JvmStatic
    fun normalizePath(path: String?): String? {
        val asUnixPath = replaceStart(path, "//", "/")

        val s = FilenameUtils.normalizeNoEndSeparator(asUnixPath, true)
        if (s == null) {
            return null
            //            throw new RuntimeException("Path '" + path  + "' was resolved higher than '//' !");
        }
        if (s.startsWith("/")) {
            return "/" + s
        }
        return s
    }

    @JvmStatic
    fun normalizeToAbsolutePath(path: String): String {
        var tmp = path

        if (path.endsWith("/")) {
            while (tmp.endsWith("/")) {
                tmp = StringUtils.removeEnd(tmp, "/")
            }
        }

        if (tmp.startsWith("//")) {
            return tmp
        }
        return "//" + tmp
    }

    /**
     * @return null if parent path is higher.
     */
    @JvmStatic
    fun getParentPath(fullPath: String?): String? {
        val tmp = normalizePath(fullPath)
        if (tmp == null) {
            return null
        }
        val i = tmp.lastIndexOf("/")

        if (i <= 2) {
            return null
        }
        return tmp.substring(0, i)
    }

    @JvmStatic
    fun removeStart(str: String?, remove: String?): String? {
        if (StringUtils.isEmpty(str) || StringUtils.isEmpty(remove)) {
            return str
        }
        if (str!!.startsWith(remove!!)) {
            val substring = str.substring(remove.length)
            if (substring.startsWith(remove)) {
                return removeStart(substring, remove)
            }
            return substring
        }
        return str
    }

    @JvmStatic
    fun replaceStart(str: String?, startsWith: String?, replaceWith: String?): String? {
        if (StringUtils.isEmpty(str) || StringUtils.isEmpty(startsWith)) {
            return str
        }
        if (str!!.startsWith(startsWith!!)) {
            val substring = RegExUtils.replaceFirst(str, startsWith, replaceWith)
            if (substring.startsWith(startsWith)) {
                return replaceStart(substring, startsWith, replaceWith)
            }
            return substring
        }
        return str
    }

    @JvmStatic
    fun getParentPath2(fullPath: String): String {
        val tmp = normalizeToAbsolutePath(fullPath)

        val p1 = Paths.get(tmp)
        val parent = p1.getParent()

        return parent.relativize(p1).toString()
    }

    @JvmStatic
    fun getChild(path: String): String? {
        val split: Array<String> = java.util.regex.Pattern.compile("/").split(path)
        return split[split.size - 1]
    }
}
