package com.github.kostyasha.yabuild.api.module

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.dsl.ModulePluginSpec
import com.github.kostyasha.yabuild.dsl.ModuleSpec
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin
import com.github.kostyasha.yabuild.plugins.module.ModulePluginInstance
import com.github.kostyasha.yabuild.utils.TaskPathResolver
import java.io.File
import org.slf4j.Logger
import org.slf4j.LoggerFactory

//import static com.github.kostyasha.yabuild.api.Project.PREIMPORTED;
/**
 * we can load modules in different ways.
 * For some cases me may want to load only single module.
 * I.e. we call task in single module.
 * TODO variants:
 * - load only required for task modules
 * - load everything in parallel
 */
abstract class ModulesSpecLoader(protected open val project: Project) {

    @JvmField
    protected var cacheable: Boolean = true

    /**
     * Loader needs to know FS path.
     */

    @Throws(YABuildException::class)
    abstract fun loadModuleSpecsForTask(taskPath: String)

    @Throws(YABuildException::class)
    abstract fun loadAllModules(loadPaths: MutableList<String>)

    @Throws(YABuildException::class)
    open fun parseModule(path: File, module: Module, cacheable: Boolean, classLoader: ClassLoader): ModuleSpec {
        return project.configurationLanguages.reader(path).module(path, module, this, cacheable, classLoader)
    }

    protected open fun createAndLoadModule(modulePath: String): Module {
        val module = Module(
            TaskPathResolver.getChild(modulePath),
            this.project, this.project.dir(modulePath)
        )
        module.setPath(modulePath)
        this.project.moduleRegistry.register(TaskPathResolver.normalizeToAbsolutePath(modulePath), module)

        // Project may contribute plugins into module.
        // Apply ModulePlugin before because it will be used by tasks.
        this.project.pluginsApply(module)

        val projectFile = this.project.dir(modulePath)
        val loadFile = project.configurationLanguages.find(projectFile, "yabuild_module")
        if (loadFile == null) {
            throw YABuildException("No module configuration in " + projectFile)
        }

        loadToModule(loadFile, module)

        module.applyLocalModifications()
        return module
    }

    /**
     * Load into Module dsl definition from file.
     */
    open fun loadToModule(loadFile: File, module: Module) {
        val moduleSpec: ModuleSpec
        try {
            moduleSpec = parseModule(
                loadFile,
                module,
                this.project.isCacheable,
                Thread.currentThread().getContextClassLoader()
            )
        } catch (e: Throwable) {
            throw YABuildException("Failed to load '" + loadFile.getAbsoluteFile() + "'", e)
        }

        module.fillFromModuleSpec(moduleSpec)

        //        for (ModulePluginSpec pluginSpec : moduleSpec.getPlugins().getPluginSpecs()) {
//            Module pluginModule = null;
//            if (pluginSpec.module != null) {
//                pluginModule = loadModule(modulePath + File.separator + pluginSpec.module);
//            }
//            module.addPluginInstance(new ModulePluginInstance(pluginSpec, pluginModule));
//        }
    }

    companion object {
        private val log: Logger? = LoggerFactory.getLogger(ModulesSpecLoader::class.java)
    }
}
