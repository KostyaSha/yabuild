package projects.reference_variable

import com.github.kostyasha.yabuild.api.io.StringProvider
import com.github.kostyasha.yabuild.tasks.PrintInputTask

def input = new StringProvider("test")

tasks.register("input", PrintInputTask) {
    it.input = input
}
