package com.github.kostyasha.yabuild.build

/**
 * TODO add task listeners.
 * TODO collect tasks statistics.
 */
abstract class BuildPlanExecutor(open val taskExecutor: TaskExecutor) {
    abstract fun execute(buildPlan: BuildPlan)
}
