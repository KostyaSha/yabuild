package com.github.kostyasha.yabuild.tasks

import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.dsl.TaskSpec
import com.github.kostyasha.yabuild.dsl.kts.TasksDsl
import java.io.File

fun TasksDsl.zip(name: String, configure: ZipSpec.() -> Unit): TaskInstance =
    register(name, ZipTask::class, ZipSpec::class, configure)

class ZipSpec(task: TaskInstance) : TaskSpec(task) {
    // Groovy continues to bind inputs through TaskSpec.
    @get:JvmName("from") @set:JvmName("from")
    var from: Any? by input(ZipTask::from, null)

    @get:JvmName("name") @set:JvmName("name")
    var name by input(ZipTask::name, null)

    fun file(path: String): File = checkNotNull(taskInstance.module).file(path)
}
