package com.github.kostyasha.yabuild.api

interface TaskInstancesDependency {
    /** All task outputs needed to prepare this value. An empty list allows immediate preparation.  */
    val taskInstances: MutableList<TaskInstance>
}
