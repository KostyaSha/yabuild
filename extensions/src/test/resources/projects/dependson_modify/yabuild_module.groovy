package projects.dependson_modify

import com.github.kostyasha.yabuild.tasks.EmptyTask

/**
 * Example of changing dependenci in other task before task registered.
 */
tasks.modify("//:task2") {
    depends("task1")
}

tasks.register("task1", EmptyTask)
tasks.register("task2", EmptyTask)
