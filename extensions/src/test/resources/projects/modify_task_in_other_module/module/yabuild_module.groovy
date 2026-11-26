package projects.modify_task_in_other_module.module

import com.github.kostyasha.yabuild.tasks.EmptyTask

tasks.modify("//:task2") {
    depends("task4")
    depends("task5")
}

tasks.register("task4", EmptyTask)
tasks.register("task5", EmptyTask)

