package projects.tasks.all

import com.github.kostyasha.yabuild.tasks.HelloWorldTask
import com.github.kostyasha.yabuild.tasks.InputStringTask
import com.github.kostyasha.yabuild.tasks.ScriptedTask

description = "This is first module in the root"

//tasks.create("mytask") {
//    depends("myotherTask", "myotherTask2")
//}
//
//tasks.create("myotherTask") {
//    exec {
//        println("Executing my other task")
//    }
//}
//
tasks.register(taskName: 'myotherTask2', taskClass: ScriptedTask) {
    exec = {
        println("Executing my other task2!")
        println("Task name : ${taskName}")
    }
}

//tasks.register("hello", HelloWorldTask)
tasks.register("inputString", InputStringTask) {
    input = 'yohoho'
}

tasks.register("inputProject", HelloWorldTask) {
//    sources = tasks.named("inputString")
}
