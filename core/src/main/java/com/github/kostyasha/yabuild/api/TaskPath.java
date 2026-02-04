package com.github.kostyasha.yabuild.api;

import static com.github.kostyasha.yabuild.utils.TaskPathResolver.normalizePath;

public class TaskPath {

    private static final String PREFIX = "//";
    private static final String SEPARATOR = "/";

    private final String taskName;
    private final String path;

    public TaskPath(String taskName, String path) {
        this.taskName = taskName;
        this.path = path;
    }

    public TaskPath(TaskParent taskParent, String taskName) {
        this.taskName = taskName;
        this.path = taskParent.getFullPath();
    }

    public String getTaskName() {
        return taskName;
    }

    public String getPath() {
        return path;
    }

    boolean isAbsolute() {
        return path.startsWith(PREFIX);
    }

    boolean isPathMissing() {
        return path == null || path.isEmpty();
    }

    public final String getPrefix() {
        return PREFIX;
    }

    public final String getSeparator() {
        return SEPARATOR;
    }

    public static TaskPath parse(TaskParent context, String ref) {
        final TaskPath parsedRef = parse(ref, true);
        String combinedPath;
        if (parsedRef.path == null) {
            // we can't combine wrong path
            combinedPath = null;
        } else if (parsedRef.path.isEmpty()) {
            combinedPath = context.getFullPath();
        } else if (parsedRef.isAbsolute()) {
            // don't care about context path, ref points absolute
            combinedPath = normalizePath(parsedRef.path);
        } else {
            combinedPath = normalizePath(context.getFullPath() + "/" + parsedRef.path);
        }

        return new TaskPath(parsedRef.taskName, combinedPath);
    }

    /**
     * - "blabla" => path = "", task name = blabla.
     *
     * @param ref task name or path with a taskname.
     */
    public static TaskPath parse(String ref)
    {
        return parse(ref, false);
    }

    /**
     *
     * @param ref string to parse
     * @param keepOriginalPath if false, then path jumps overhead become null
     */
    public static TaskPath parse(String ref, boolean keepOriginalPath) {
        String refTaskName;
        String refPath = "";

        final String[] split = ref.split(":");
        if (split.length == 1) {
            // then it task
            refTaskName = split[0];
        } else if (split.length == 2) {
            if (keepOriginalPath) {
                refPath = split[0];
            } else {
                refPath = normalizePath(split[0]);
            }
            refTaskName = split[1];
        } else {
            throw new IllegalArgumentException("Unknown reference : " + ref);
        }

        return new TaskPath(refTaskName, refPath);
    }

    public String getFullPath() {
        return path + ":" + taskName;
    }
}
