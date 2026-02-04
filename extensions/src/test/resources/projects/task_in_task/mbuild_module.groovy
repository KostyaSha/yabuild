package projects.task_in_task

import com.github.kostyasha.yabuild.tasks.HelloWorldTask
import com.github.kostyasha.yabuild.tasks.InputStringTask
import com.github.kostyasha.yabuild.tasks.OutputStringTask
import com.github.kostyasha.yabuild.tasks.InputOutputStringTask
import com.github.kostyasha.yabuild.tasks.PrintInputTask
import com.github.kostyasha.yabuild.tasks.ScriptedTask

tasks.register("task1", ScriptedTask) {
    exec = {
        logln("Executing my other task")

//        //via methodMissing
//        t_print_input(input:
//                t_input_output_string(
//                        input: t_output_string()
//                )
//        )

        callTask(HelloWorldTask)
        callTask(InputStringTask, { input = "text" })

        callTask(PrintInputTask) {
            input = callTask(InputOutputStringTask) {
                input = callTask(OutputStringTask)
            }
        }

        //named args
        callTask(PrintInputTask.class,
                input: callTask(InputOutputStringTask.class, input: callTask(OutputStringTask.class)))
    }
}

//tasks.register("myotherTask2", ScriptedTask) {
//    depends tasks.myotherTask
//    depends tasks.named("mytask")
//    exec = {
//        println("Executing my other task2!")
//        println("Task name : ${taskName}")
//        println("I depend on ${depends.stream().map { d -> d.taskName }.toList()}")
//    }
//}

