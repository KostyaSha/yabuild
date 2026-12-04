package com.github.kostyasha.yabuild.plugins.clean

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.TaskResult
import com.github.kostyasha.yabuild.api.TaskState
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import org.apache.commons.io.FileUtils

class CleanProjectPlugin(project: Project) : ProjectPlugin(project) {
    private val root = project.moduleRegistry.getOrCreateModule(project.rootModulePath)
    private val cleanAll = checkNotNull(root.tasksPlugin.DSL.register("cleanAll", CleanTask::class.java).taskSpec)

    init {
        cleanAll.depends(registerClean(root))
    }

    override fun apply(module: Module?) {
        if (module == null || module === root) return
        val clean = registerClean(module)
        // Module plugins are applied in parallel during project loading.
        synchronized(cleanAll) { cleanAll.depends(clean) }
    }

    private fun registerClean(module: Module) = module.tasksPlugin.DSL.register("clean", CleanTask::class.java)
}

@Task(version = 1)
class CleanTask : AbstractTask() {
    override val isAlwaysRun get() = true

    // The task can remove its own directory, including any state.
    override fun getPreviousState(): TaskState? = null
    override fun deleteState() = Unit
    override fun saveState() = Unit

    override fun run() {
        doBuild()
        setResult(TaskResult.SUCCESS)
    }

    override fun doBuild() {
        val module = getModule()
        val project = module.project
        val root = project.projectDir.toPath().toRealPath()
        val directory = module.moduleDir?.toPath()?.toRealPath() ?: return
        if (!directory.startsWith(root)) return
        val cache = directory.resolve(Project.MODULE_TMPDIR)
        // Two module paths can resolve to the same directory.
        synchronized(project) {
            if (!Files.exists(cache, NOFOLLOW_LINKS)) return
            FileUtils.forceDelete(cache.toFile())
            logln("Cleared ", root.relativize(cache).toString())
        }
    }
}
