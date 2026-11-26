package projects.task_dependson

import com.github.kostyasha.yabuild.tasks.EmptyTask
import com.github.kostyasha.yabuild.tasks.ScriptedTask

description = "This is first module in the root"

tasks.register("mytask", EmptyTask) {
    depends("myotherTask")
}

tasks.register("myotherTask", ScriptedTask) {
    exec = {
        println("Executing my other task")
    }
}

println(tasks.myotherTask)

tasks.register("myotherTask2", ScriptedTask) {
    depends tasks.myotherTask
    depends tasks.named("mytask")
    exec = {
        println("Executing my other task2!")
        println("Task name : ${taskName}")
        println("I depend on ${depends.stream().map { d -> d.taskName }.toList()}")
    }
}

