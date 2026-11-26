package com.github.kostyasha.yabuild.api;

import java.util.List;

public interface TaskInstancesDependency {
    /** All task outputs needed to prepare this value. An empty list allows immediate preparation. */
    List<TaskInstance> getTaskInstances();
}
