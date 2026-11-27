package com.github.kostyasha.yabuild.build

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.TaskResult
import com.github.kostyasha.yabuild.api.isolation.withContextLoader
import com.github.kostyasha.yabuild.exceptions.TaskInputException
import com.github.kostyasha.yabuild.exceptions.taskInputCause
import com.github.kostyasha.yabuild.logging.BuildEvent
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.slf4j.LoggerFactory

class ParallelBuildPlanExecutor(taskExecutor: TaskExecutor, private val jobs: Int) : BuildPlanExecutor(taskExecutor) {
    init {
        require(jobs > 0) { "jobs must be positive" }
    }

    override fun execute(plan: BuildPlan) {
        plan.start()
        plan.result = TaskResult.FAIL
        val workers = Executors.newFixedThreadPool(jobs)
        // Input binding can progress even when every task worker is busy.
        val preparation = Executors.newSingleThreadExecutor()
        try {
            if (plan.buildOrder.isEmpty()) return
            executeTasks(plan, workers, preparation)
            plan.result = plan.buildOrder.minBy { checkNotNull(it.getResult()).getOrdinal() }.getResult()
        } catch (e: ExecutionException) {
            if (e.taskInputCause() == null) log.error("Parallel build failed", e.cause)
            else log.debug("Parallel input check failed", e.cause)
        } catch (e: TaskInputException) {
            log.debug("Could not prepare parallel inputs", e)
        } catch (e: RuntimeException) {
            log.error("Could not schedule parallel build", e)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        } finally {
            workers.shutdownNow()
            preparation.shutdownNow()
            awaitTermination(workers, preparation)
            plan.end()
        }
    }

    private fun executeTasks(plan: BuildPlan, workers: ExecutorService, preparation: ExecutorService) {
        // Snapshot provider declarations before any worker can materialize or mutate them.
        val prerequisites = plan.buildOrder.associateWith(plan::getPrerequisites)
        val inputs = plan.buildOrder.associateWith { task ->
            if (prerequisites.getValue(task).isEmpty()) emptyList()
            else try {
                task.getModule().project.fieldsInitializer.planEarlyInputs(task)
            } catch (e: TaskInputException) {
                task.reportInputFailure(e, "Failed to plan input preparation")
                throw e
            }
        }
        val finished = mutableMapOf<String, CompletableFuture<Void>>()
        for (task in plan.buildOrder) {
            val dependencies = prerequisites.getValue(task).map { finished.getValue(it.getFullPath()) }
            val early = inputs.getValue(task)
            val ready = early.map { input ->
                val producers = input.producers.map { finished.getValue(it.fullPath) }
                after(producers).thenRunAsync({
                    try {
                        task.progress("Preparing input '${input.fieldName}'")
                        withContextLoader(task.executionLoader) { input.bind.run() }
                        val logger = task.getModule().project.buildLogger
                        if (!logger.reportsInputs()) logger.emit(BuildEvent.InputPrepared(task.getFullPath(), input.fieldName))
                    } catch (e: Throwable) {
                        task.reportInputFailure(e, "Failed to prepare '${input.fieldName}'")
                        throw IllegalStateException("Preparing '${input.fieldName}' of ${task.getFullPath()}", e)
                    }
                }, preparation)
            }
            finished[task.getFullPath()] = after(dependencies + ready).thenRunAsync({
                if (early.isNotEmpty()) {
                    // The task spec may be reused. Only replace this execution's pending bindings.
                    task.otherProperties = (task.otherProperties.orEmpty() - early.map { it.fieldName }.toSet()).toMutableMap()
                }
                taskExecutor.execTask(task)
                check(task.getResult() != TaskResult.FAIL) { "Task ${task.getFullPath()} failed" }
            }, workers)
        }
        after(finished.values).get()
    }

    private fun AbstractTask.reportInputFailure(error: Throwable, operation: String) {
        setResult(TaskResult.FAIL)
        val logger = getModule().project.buildLogger
        logger.emit(failureMessage(error, operation))
        logger.emit(BuildEvent.Finished(getFullPath(), TaskResult.FAIL))
    }

    private fun after(futures: Collection<CompletableFuture<Void>>) =
        CompletableFuture.allOf(*futures.toTypedArray())

    private fun awaitTermination(vararg pools: ExecutorService) {
        var interrupted = Thread.interrupted()
        for (pool in pools) {
            while (!pool.isTerminated) {
                try {
                    pool.awaitTermination(1, TimeUnit.DAYS)
                } catch (_: InterruptedException) {
                    interrupted = true
                }
            }
        }
        if (interrupted) Thread.currentThread().interrupt()
    }

    private companion object {
        val log = LoggerFactory.getLogger(ParallelBuildPlanExecutor::class.java)
    }
}
