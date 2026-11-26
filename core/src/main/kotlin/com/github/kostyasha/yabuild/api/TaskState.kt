package com.github.kostyasha.yabuild.api

import com.github.kostyasha.yabuild.api.io.Product
import java.io.Serial
import java.io.Serializable
import java.util.HashMap
import java.util.function.Consumer

open class TaskState : Serializable {
    var isolationId: String? = null
    private var taskVersion: Int? = null
    open var implementationClasses: MutableMap<String, String>? = null
    open var implementationStrategy: String? = null

    val inputs: MutableMap<String, Any?> = HashMap()

    open var output: Any? = null

    open fun getTaskVersion(): Int? {
        return taskVersion
    }

    open fun setTaskVersion(taskVersion: Int) {
        this.taskVersion = taskVersion
    }

    open fun getInput(fieldName: String?): Any? {
        return inputs.get(fieldName)
    }

    open fun putInput(fieldName: String, value: Any?) {
        inputs.put(fieldName, value)
    }

    open fun putOutput(output: Any?) {
        this.output = output
    }

    open val outputChangeStatus: ChangeStatus
        /**
         * Verify that output files was not modified locally between runs.
         */
        get() = getOutputChangeStatus(null)

    open fun getOutputChangeStatus(explain: Consumer<String>?): ChangeStatus {
        if (output is MutableCollection<*>) {
            for (o in output as Collection<*>) {
                if (o is Product) {
                    if (!o.srcFile.exists()) {
                        // fast check
                        if (explain != null) explain.accept("Output '" + o.dst + "' is missing.")
                        return ChangeStatus.CHANGED
                    }
                    if (o.isChanged) {
                        if (explain != null) explain.accept("Output '" + o.dst + "' differs from the saved fingerprint.")
                        return ChangeStatus.CHANGED
                    }
                }
            }
        }
        // TODO review logic
        return ChangeStatus.UPTODATE
    }

    companion object {
        @Serial
        private const val serialVersionUID = 1L
    }
}
