package com.github.kostyasha.yabuild.build

import com.github.kostyasha.yabuild.api.TaskResult
import com.github.kostyasha.yabuild.exceptions.TaskFailure

/**
 * Each task processes one by one.
 * 1. TODO? execute doFirst()
 * 3. prepare task inputs
 * 4. check UP-TO date status
 * 5. TODO? execute doLast()
 */
open class SequentialBuildPlanExecutor(taskExecutor: TaskExecutor) : BuildPlanExecutor(taskExecutor) {
    override fun execute(buildPlan: BuildPlan) {
        buildPlan.start()
        var buildPlanResult = if (buildPlan.buildOrder.isEmpty()) TaskResult.FAIL else TaskResult.UPTODATE

        try {
            for (task in buildPlan.buildOrder) {
                taskExecutor.execTask(task)
                val result = checkNotNull(task.getResult())
                if (result.getOrdinal() < buildPlanResult.getOrdinal()) {
                    buildPlanResult = result
                }
            }
        } catch (e: TaskFailure) {
            buildPlanResult = TaskResult.FAIL
        } catch (e: InterruptedException) {
            buildPlanResult = TaskResult.FAIL
        } finally {
            buildPlan.result = buildPlanResult
            buildPlan.end()
        }
    }
}
