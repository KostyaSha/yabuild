package com.github.kostyasha.yabuild.api.io;

import com.github.kostyasha.yabuild.api.TaskParent;

import java.io.File;
import java.io.Serial;
import java.io.Serializable;

public class DirectoryProvider implements InputProvider<File>, Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private transient final TaskParent parent;
    private final String dir;

    public DirectoryProvider(TaskParent parent, String dir) {
        this.parent = parent;
        this.dir = dir;
    }

    public File get() {
        return parent.dir(dir);
    }

    public boolean isChanged(DirectoryProvider compare) {
        final TaskParent otherParent = compare.parent;
        if (otherParent != null && !parent.getFullPath().equals(otherParent.getFullPath())
            || !dir.equals(compare.dir)) {
            return true;
        }
        return false;
    }
}
