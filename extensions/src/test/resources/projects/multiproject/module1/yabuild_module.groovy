package projects.multiproject.module1

import com.github.kostyasha.yabuild.tasks.EmptyTask
import com.github.kostyasha.yabuild.tasks.ScriptedTask

description = "subproject1 description"

tasks.register("subproject3task", EmptyTask) {
    depends("myotherTask", "myotherTask2")
}

tasks.register("myotherTask", ScriptedTask) {
    exec = {
        println("Executing subproject1: ${taskName}")
    }
}

["pvrtc","etc2"].each { format ->
    tasks.register("repack_${format}", ScriptedTask) {
        depends("//:mytask") // from the root
        exec = {
            println("Executing subproject1: ${taskName}")
        }
    }
}

tasks.register("myotherTask2", ScriptedTask) {
    depends("//:myotherTask")
    exec = {
        println("Executing my other task2")
    }
}
