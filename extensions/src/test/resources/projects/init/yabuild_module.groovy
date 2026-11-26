package projects.init

import com.github.kostyasha.yabuild.tasks.ScriptedTask

description = "This is first module in the root"

tasks.create("mytask") {
    depends("myotherTask", "myotherTask2")
}

tasks.create("myotherTask", ScriptedTask) {
    exec {
        println("Executing my other task")
    }
}

tasks.create("myotherTask2", ScriptedTask) {
    exec {
        println("Executing my other task2!")
        println("Task name : ${taskName}")
    }
}


