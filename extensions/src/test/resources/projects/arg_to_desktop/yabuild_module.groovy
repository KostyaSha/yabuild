package projects.arg_to_desktop

import com.github.kostyasha.yabuild.tasks.OutputStringTask
import com.github.kostyasha.yabuild.tasks.InputOutputStringTask
import com.github.kostyasha.yabuild.tasks.PrintInputTask

tasks.register("out", OutputStringTask)

tasks.register("input-output", InputOutputStringTask) {
    input = tasks.named("out")
}

tasks.register("task", PrintInputTask) {
    input = tasks.named("input-output")
}
