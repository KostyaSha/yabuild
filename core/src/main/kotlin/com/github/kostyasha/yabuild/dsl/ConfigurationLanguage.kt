package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.ModulesSpecLoader
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.io.File
import java.util.ServiceLoader
import java.util.concurrent.ConcurrentHashMap

interface ConfigurationLanguage {
    val suffix: String
    fun project(file: File, project: Project, cached: Boolean): ProjectSpec
    fun module(file: File, module: Module, loader: ModulesSpecLoader, cached: Boolean, parent: ClassLoader): ModuleSpec
}

class ConfigurationLanguages {
    private val providers by lazy { ServiceLoader.load(ConfigurationLanguage::class.java).toList() }

    fun reader(file: File): ConfigurationLanguage =
        providers.singleOrNull { it.suffix == file.extension }
            ?: throw YABuildException("No unique configuration provider for ${file.name}")

    fun find(directory: File, name: String): File? = providers
        .map { File(directory, "$name.${it.suffix}") }
        .filter { it.isFile }
        .sortedBy { it.extension }
        .firstOrNull()
}

/** Script classes defined in memory, available to incremental implementation tracking. */
class ScriptBytecode {
    private val classes = ConcurrentHashMap<ClassLoader, Map<String, ByteArray>>()

    fun record(loader: ClassLoader, bytes: Map<String, ByteArray>) { classes[loader] = bytes }
    fun classBytes(loader: ClassLoader, name: String): ByteArray? = classes[loader]?.get(name)
}
