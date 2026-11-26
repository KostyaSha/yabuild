package projects.input_string

import com.github.kostyasha.yabuild.tasks.InputStringTask


tasks.register("task1", InputStringTask) {
    input = "task1"
}
tasks.register("task2", InputStringTask) {
    input = "task2"
}

tasks.modify("//module:task4") {
    input = "task4 modified by //"
}
