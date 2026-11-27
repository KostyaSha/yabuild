package com.github.kostyasha.yabuild.tasks.java

import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.dsl.TaskSpec
import com.github.kostyasha.yabuild.dsl.kts.TasksDsl
import com.github.kostyasha.yabuild.tasks.input

fun TasksDsl.sync(name: String, configure: SyncSpec.() -> Unit): TaskInstance =
    register(name, SyncTask::class, SyncSpec::class, configure)

class SyncSpec(task: TaskInstance) : TaskSpec(task) {
    @get:JvmName("from") @set:JvmName("from")
    var from: Any? by input(SyncTask::from, null)

    @get:JvmName("to") @set:JvmName("to")
    var to: Any? by input(SyncTask::to, null)
}
