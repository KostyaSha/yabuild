package projects.circular

import com.github.kostyasha.yabuild.TestTask

tasks.register("mytask", TestTask) {
    depends("myotherTask")
}

tasks.register("myotherTask", TestTask) {
   depends("myotherTask2")
}

tasks.register("myotherTask2", TestTask) {
   depends("mytask")
}
