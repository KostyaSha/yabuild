package com.github.kostyasha.yabuild.dsl.kts

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.ModulesSpecLoader
import com.github.kostyasha.yabuild.dsl.ConfigurationLanguage
import java.io.File

class KotlinConfiguration : ConfigurationLanguage {
    override val suffix = "kts"
    private val host = KotlinScriptHost()

    override fun project(file: File, project: Project, cached: Boolean) = YabuildDsl.runProjectScript(file, project, host)

    override fun module(file: File, module: Module, loader: ModulesSpecLoader, cached: Boolean, parent: ClassLoader) =
        YabuildDsl.runModuleScript(file, module, loader, host)
}
