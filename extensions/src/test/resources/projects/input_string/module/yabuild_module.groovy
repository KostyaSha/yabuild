package projects.input_string.module

import com.github.kostyasha.yabuild.tasks.InputStringTask

tasks.modify("//:task2") {
    input = "task2 modified from //module"
}

tasks.register("task4", InputStringTask) {
    input = "task4"
}
tasks.register("task5", InputStringTask) {
    input = "task5"
}

