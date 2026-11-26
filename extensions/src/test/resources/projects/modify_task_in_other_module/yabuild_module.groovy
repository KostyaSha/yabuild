package projects.modify_task_in_other_module

import com.github.kostyasha.yabuild.tasks.EmptyTask

tasks.modify("task2") {
    depends("task1")
}

tasks.register("task1", EmptyTask)
tasks.register("task2", EmptyTask)

