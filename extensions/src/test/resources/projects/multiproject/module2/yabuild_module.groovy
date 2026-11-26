package projects.multiproject.module2

import com.github.kostyasha.yabuild.tasks.EmptyTask
import com.github.kostyasha.yabuild.tasks.ScriptedTask

description = "subproject2"

tasks.register("mytask", EmptyTask) {
    depends("myotherTask", "myotherTask2")
}

tasks.register("myotherTask", ScriptedTask) {
    exec = {
        println("Executing my other task")
    }
}

tasks.register("myotherTask2", ScriptedTask) {
    exec = {
        println("Executing my other task2")
    }
}
