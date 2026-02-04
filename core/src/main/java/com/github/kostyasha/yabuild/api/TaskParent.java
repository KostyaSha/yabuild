package com.github.kostyasha.yabuild.api;

import java.io.File;
import java.io.PrintStream;

/**
 * All methods required to run task from module or under other task.
 */
public interface TaskParent {

    /**
     * Parent which holds this object.
     */
    TaskParent getParent();

    /**
     * Log without new line.
     */
    void log(Object... strings);

    /**
     * Log with a new line in the end.
     */
    void logln(Object... strings);

    /**
     * Log output stream. I.e. for passing to child process execution.
     */
    PrintStream getPrintStream();

    /**
     *
     */
    File file(String fileName);

    /**
     * File under this hierarchy element dir.
     */
    File dir(String fileName);

    String getPath();

    /**
     * Full task path including all parents upto Project root.
     */
    String getFullPath();

    String resolveTaskId(AbstractTask task, String id);

}
