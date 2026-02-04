package com.github.kostyasha.yabuild.utils;

import com.github.kostyasha.yabuild.api.TaskParent;
import com.github.kostyasha.yabuild.api.TaskPath;
import com.github.kostyasha.yabuild.graph.GraphTaskNode;
import org.apache.commons.lang3.RegExUtils;
import org.apache.commons.lang3.StringUtils;

import java.nio.file.Path;
import java.nio.file.Paths;

import static org.apache.commons.io.FilenameUtils.normalizeNoEndSeparator;


public class TaskPathResolver {

    private TaskPathResolver() {
    }

    /**
     * For graph we need module name and task name,
     * but this Pair is also useful in other places;
     */
    public static GraphTaskNode fromTaskPath(String taskPath) {
        final String[] split = taskPath.split(":");
        if (split.length == 1) {
            throw new IllegalStateException("Wrong taskPath: " + taskPath);
        }
        return new GraphTaskNode(split[0], split[1]);
    }

    /**
     * @param taskParent which belong task.
     * @param reference  path written in this module.
     */
    public static String resolveFullPath(TaskParent taskParent, String reference) {

        final TaskPath parse = TaskPath.parse(taskParent, reference);

//        final String moduleRefAsUnix = taskParent.getFullPath().substring(1);
//        Path.of(moduleRefAsUnix);

        return parse.getFullPath();
    }

    /**
     * Expand "../", "./" references in a string.
     * Removes trailing "/".
     *
     * @return null if path resolved higher than root.
     */
    public static String normalizePath(String path) {

        String asUnixPath = replaceStart(path, "//", "/");

        final String s = normalizeNoEndSeparator(asUnixPath, true);
        if (s == null) {
            return null;
//            throw new RuntimeException("Path '" + path  + "' was resolved higher than '//' !");
        }
        if (s.startsWith("/")) {
            return "/" + s;
        }
        return s;
    }


    public static String normalizeToAbsolutePath(String path) {
        String tmp = path;

        if (path.endsWith("/")) {
            while (tmp.endsWith("/")) {
                tmp = StringUtils.removeEnd(tmp, "/");
            }
        }

        if (tmp.startsWith("//")) {
            return tmp;
        }
        return "//" + tmp;
    }


    /**
     * @return null if parent path is higher.
     */
    public static String getParentPath(String fullPath) {
        final String tmp = normalizePath(fullPath);
        if (tmp == null) {
            return null;
        }
        final int i = tmp.lastIndexOf("/");

        if (i <= 2) {
            return null;
        }
        return tmp.substring(0, i);
    }

    public static String removeStart(final String str, final String remove) {
        if (StringUtils.isEmpty(str) || StringUtils.isEmpty(remove)) {
            return str;
        }
        if (str.startsWith(remove)) {
            final String substring = str.substring(remove.length());
            if (substring.startsWith(remove)) {
                return removeStart(substring, remove);
            }
            return substring;
        }
        return str;
    }

    public static String replaceStart(final String str, final String startsWith, final String replaceWith) {
        if (StringUtils.isEmpty(str) || StringUtils.isEmpty(startsWith)) {
            return str;
        }
        if (str.startsWith(startsWith)) {
            final String substring = RegExUtils.replaceFirst(str, startsWith, replaceWith);
            if (substring.startsWith(startsWith)) {
                return replaceStart(substring, startsWith, replaceWith);
            }
            return substring;
        }
        return str;
    }

    public static String getParentPath2(String fullPath) {
        final String tmp = normalizeToAbsolutePath(fullPath);

        Path p1 = Paths.get(tmp);
        final Path parent = p1.getParent();

        return parent.relativize(p1).toString();
    }

    public static String getChild(String path) {
        final String[] split = path.split("/");
        return split[split.length -1];
    }
}
