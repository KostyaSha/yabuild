package com.github.kostyasha.yabuild.tasks

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.dsl.ScriptActions
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.exceptions.YABuildException

/**
 * Task allows to write code as `exec` parameter in task definition.
 * i.e.
 * <pre>
 * tasks.create("myotherTask", ScriptedTask) {
 * exec = {
 * println("Executing my other task")
 * }
 * }
</pre> *
 */
@Task
open class ScriptedTask : AbstractTask() {
    @Input(required = false)
    var runAlways: Boolean = true

    /**
     * Closure that will be executed as task action.
     */
    @Input(required = false)
    @JvmField
    var exec: Any? = null

    @Output
    var out: Any? = null

    @Throws(YABuildException::class, InterruptedException::class)
    override fun doBuild() {
        if (exec != null) {
            // execute method in context of this Task
            // then '$taskName' will resolve
            out = ScriptActions.invoke(exec!!, this, this)
        }
    }
    fun getExec() = exec

}
