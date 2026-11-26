package projects.multiproject

import com.github.kostyasha.yabuild.tasks.EmptyTask
import com.github.kostyasha.yabuild.tasks.ScriptedTask

description = "This project in the root"

tasks.register("mytask", ScriptedTask) {
    depends("myotherTask", "myotherTask2")
    exec = {
        println("Executing root: ${taskName}")
    }
}

def myVar = "my variable"
tasks.register("myotherTask", ScriptedTask) {
    exec = {
        println("Executing description: ${taskName}")
        println("Printing myVar: ${myVar}")
    }
}

tasks.register("hello", EmptyTask)

tasks.register("myotherTask2", ScriptedTask) {
    exec = {
        println("Executing root: ${taskName}")
    }
}

tasks.register("root_task", EmptyTask) {
    depends("//module1:myotherTask")
}

// exception
//tasks.register("root_task", InputStringTask) {
//    depends("//module1:myotherTask")
//}
