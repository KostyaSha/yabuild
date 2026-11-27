package com.github.kostyasha.yabuild.build

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.ChangeStatus
import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.TaskResult
import com.github.kostyasha.yabuild.api.TaskState
import com.github.kostyasha.yabuild.api.TaskVersionStrategy
import com.github.kostyasha.yabuild.api.io.field.FieldsProcessor
import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.api.isolation.withContextLoader
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.exceptions.TaskFailure
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.exceptions.taskInputCause
import com.github.kostyasha.yabuild.logging.BuildEvent
import java.io.IOException
import java.nio.file.Files
import java.util.ArrayList
import java.util.HashMap
import java.util.TreeSet
import org.slf4j.Logger
import org.slf4j.LoggerFactory

open class DefaultTaskExecutor(fieldsProcessor: FieldsProcessor) : TaskExecutor(fieldsProcessor) {
    internal var rerunTaskPaths: Set<String> = emptySet()
    internal var alwaysRunTaskPaths: Set<String> = emptySet()
    private val strategies: MutableMap<Class<out TaskVersionStrategy>, TaskVersionStrategy> =
        HashMap<Class<out TaskVersionStrategy>, TaskVersionStrategy>()

    @Synchronized
    private fun strategyFor(type: Class<out TaskVersionStrategy>): TaskVersionStrategy {
        return strategies.computeIfAbsent(type) { strategy: Class<out TaskVersionStrategy>? ->
            try {
                return@computeIfAbsent strategy!!.getConstructor().newInstance()
            } catch (e: ReflectiveOperationException) {
                throw YABuildException("Cannot construct task version strategy " + strategy!!.getName(), e)
            }
        }
    }

    private var explain = false

    open fun setExplain(explain: Boolean) {
        this.explain = explain
    }

    @Throws(TaskFailure::class, InterruptedException::class)
    override fun execTask(task: AbstractTask) = withContextLoader(task.executionLoader) { execute(task) }

    private fun execute(task: AbstractTask) {
        val output = task.getModule().project.buildLogger
        var path = task.getFullPath()
        val fieldsInitializer = task.getModule().project.fieldsInitializer

        try {
            val annotation = task.javaClass.getAnnotation(Task::class.java)
                ?: throw YABuildException("Task annotation annotation not found")
            // Only before task execution when all dependencies are built.
            if (!task.isInTask) task.progress("Checking inputs")
            fieldsInitializer.initializeFields(task)
            path = task.getFullPath()
            // we don't need otherProperties anymore
            task.clearOtherProperties()

            // resolve unique id  under parent
            task.taskId

            // now we can compare previous run and new run.
            val reasons: MutableList<String>? = if (explain) ArrayList<String>() else null
            if (path in rerunTaskPaths) {
                Files.deleteIfExists(task.file(Project.TASK_STATE_FILE).toPath())
                task.previousState = null
                reasons?.add("Cached task state reset by --rerun.")
            }
            var changeStatus = if (explain)
                fieldsProcessor.processFields(task, reasons)
            else
                fieldsProcessor.processFields(task)

            val previousState = task.getPreviousState()
            val version = annotation.version
            val automatic = version == Task.AUTO_VERSION
            var implementation: MutableMap<String, String>? = null
            val strategy = if (automatic) strategyFor(annotation.strategy.java) else null
            if (strategy != null) {
                try {
                    synchronized(strategy) {
                        implementation = java.util.Map.copyOf<String, String>(strategy.snapshot(task))
                    }
                } catch (e: IOException) {
                    // A custom loader may execute generated classes without exposing their bytes.
                    if (explain) reasons!!.add("Implementation checksum unavailable: " + e.message)
                    log.debug("Could not fingerprint task implementation", e)
                }
            }

            if (previousState == null || previousState.getTaskVersion() == null) {
                changeStatus = ChangeStatus.NEW
                if (explain) {
                    reasons!!.add(if (previousState == null) "No saved task state." else "Saved state has no task version.")
                }
            } else {
                val previousVersion = previousState.getTaskVersion()
                // Older automatic snapshots stored a numeric version alongside their checksums.
                val wasAutomatic =
                    previousVersion == Task.AUTO_VERSION || previousState.implementationClasses != null
                val changed: Boolean
                if (automatic != wasAutomatic) {
                    changed = true
                    if (explain) reasons!!.add(
                        if (automatic)
                            "Switched to automatic implementation tracking."
                        else
                            "Switched to manual task version " + version + "."
                    )
                } else if (automatic) {
                    changed = automaticVersionChanged(previousState, strategy!!, implementation, reasons)
                } else {
                    changed = previousVersion != version
                    if (changed) {
                        val message = "Task version changed from " + previousVersion + " to " + version + "."
                        if (explain) reasons!!.add(message)
                        else task.logln(message)
                    }
                }
                if (changed && changeStatus.level > ChangeStatus.CHANGED.level) changeStatus = ChangeStatus.CHANGED
            }

            if (previousState != null && (previousState.isolationId ?: IsolationMode.NONE.id) != task.isolationId) {
                if (changeStatus.level > ChangeStatus.CHANGED.level) changeStatus = ChangeStatus.CHANGED
                reasons?.add("Task classloading policy changed to ${task.isolationId}.")
            }

            if (task.isAlwaysRun) {
                changeStatus = ChangeStatus.ALWAYSRUN
                if (explain) reasons!!.add("Task is configured to always run.")
            }
            if (path in alwaysRunTaskPaths) {
                changeStatus = ChangeStatus.ALWAYSRUN
                reasons?.add("Task was marked to always run by --always-run.")
            }

            task.progress(task.taskId + " " + changeStatus.text)

            if (explain) {
                if (changeStatus.level >= ChangeStatus.UPTODATE.level) {
                    reasons!!.add("Inputs and recorded output are up to date.")
                }
                for (reason in reasons!!) {
                    task.logln("  ", reason)
                }
            }

            if (changeStatus.level < ChangeStatus.UPTODATE.level) {
                // delete task dir
//                task.cleanTaskDir();
                // delete only when we do build
                task.deleteState()
                task.run()
                try {
                    task.saveState(implementation)
                } catch (ex: IOException) {
                    log.error("Failed to save task state", ex)
                    throw ex
                }
            } else {
                log.debug("Skipping task build.")
                // skip building
                task.reusePreviousOutput()
            }
        } catch (t: Throwable) {
            task.setResult(TaskResult.FAIL)
            task.deleteState()
            output.emit(task.failureMessage(t))
            if (t.taskInputCause() == null) log.error("Failed build", t)
            else log.debug("Input check failed", t)
            throw TaskFailure(t)
        } finally {
            task.getPrintStream().flush()
            output.emit(BuildEvent.Finished(path, checkNotNull(task.getResult())))
        }
    }

    companion object {
        private val log: Logger = LoggerFactory.getLogger(DefaultTaskExecutor::class.java)

        private fun automaticVersionChanged(
            previous: TaskState, strategy: TaskVersionStrategy,
            implementation: MutableMap<String, String>?, reasons: MutableList<String>?
        ): Boolean {
            var previousStrategy = previous.implementationStrategy
            if (previousStrategy == null) previousStrategy = ImplementationClasses::class.java.getName()
            val currentStrategy = strategy.javaClass.getName()
            if (currentStrategy != previousStrategy) {
                if (reasons != null) {
                    reasons.add("Implementation strategy changed from " + previousStrategy + " to " + currentStrategy + ".")
                }
                return true
            }
            return implementation == null || fingerprintsChanged(
                strategy.inputLabel(), previous.implementationClasses,
                implementation, reasons
            )
        }

        private fun fingerprintsChanged(
            label: String,
            previous: MutableMap<String, String>?,
            current: MutableMap<String, String>,
            reasons: MutableList<String>?
        ): Boolean {
            if (previous == null) {
                if (reasons != null) reasons.add("No saved " + label.lowercase() + " checksums.")
                return true
            }
            if (previous == current) return false
            if (reasons != null) {
                val names: MutableSet<String> = TreeSet<String>(previous.keys)
                names.addAll(current.keys)
                for (name in names) {
                    val reason: String?
                    if (!previous.containsKey(name)) reason = "added"
                    else if (!current.containsKey(name)) reason = "removed"
                    else if (current.get(name) != previous.get(name)) reason = "checksum changed"
                    else continue
                    reasons.add(label + " '" + name + "': " + reason + ".")
                }
            }
            return true
        }
    }
}
