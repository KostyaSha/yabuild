package com.github.kostyasha.yabuild.api.module

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.util.function.Consumer

open class AllModulesSpecLoader(project: Project) : ModulesSpecLoader(project) {
    @Throws(YABuildException::class)
    override fun loadModuleSpecsForTask(taskPath: String) {
        createAndLoadModule(taskPath)
    }

    @Throws(YABuildException::class)
    override fun loadAllModules(loadPaths: MutableList<String>) {
        loadPaths.forEach(Consumer { modulePath: String -> this.createAndLoadModule(modulePath) })
    }
}
