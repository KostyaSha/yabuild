package com.github.kostyasha.yabuild.plugins.yaml_config

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.TaskPath
import com.github.kostyasha.yabuild.api.io.DirectoryBuilder
import com.github.kostyasha.yabuild.api.io.ProductsBuilder
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.ModulesSpecLoader
import com.github.kostyasha.yabuild.api.module.SourceScopeKind
import com.github.kostyasha.yabuild.dsl.ConfigurationLanguage
import com.github.kostyasha.yabuild.dsl.ModuleSpec
import com.github.kostyasha.yabuild.dsl.ProjectSpec
import com.github.kostyasha.yabuild.dsl.ServiceEntry
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.dsl.TaskDeclaration
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin
import java.io.File
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml as YamlParser
import org.yaml.snakeyaml.constructor.AbstractConstruct
import org.yaml.snakeyaml.constructor.SafeConstructor
import org.yaml.snakeyaml.nodes.MappingNode
import org.yaml.snakeyaml.nodes.Node
import org.yaml.snakeyaml.nodes.ScalarNode
import org.yaml.snakeyaml.nodes.Tag

abstract class YamlConfiguration : ConfigurationLanguage {
    class Yaml : YamlConfiguration() { override val suffix = "yaml" }
    class Yml : YamlConfiguration() { override val suffix = "yml" }

    override fun project(file: File, project: Project, cached: Boolean): ProjectSpec = ProjectSpec().also { spec ->
        readFiles(file) { document ->
            document.checkKeys("debug", "includeModules", "includeProjects", "services")
            document.values["debug"]?.let {
                spec.setDebug(it as? Boolean ?: document.error("'debug' must be a boolean"))
            }
            document.strings("includeModules").forEach(spec::includeModule)
            for ((name, directory) in document.mapping("includeProjects").values) {
                spec.includeProject(document.string(directory, "includeProjects.$name"), name)
            }
            for ((name, className) in document.mapping("services").values) {
                val type = project.baseClassLoader.loadClass(document.string(className, "services.$name"))
                    .asSubclass(ProjectPlugin::class.java)
                spec.addService(ServiceEntry().apply {
                    named = name
                    setClass(type)
                })
            }
        }
    }

    override fun module(
        file: File, module: Module, loader: ModulesSpecLoader, cached: Boolean, parent: ClassLoader
    ): ModuleSpec = ModuleSpec(module, loader).also { spec ->
        readFiles(file) { document ->
            document.checkKeys("description", "sourceScopes", "tasks")
            document.optionalString("description")?.let { spec.description = it }
            spec.sourceScopes {
                for ((name, raw) in document.mapping("sourceScopes").values) {
                    val config = document.mapping(raw, "sourceScopes.$name")
                    config.checkKeys("kind", "java", "kotlin", "resources")
                    val kind = when (config.optionalString("kind") ?: if (name == "test") "test" else "main") {
                        "test" -> SourceScopeKind.TEST
                        "main" -> SourceScopeKind.MAIN
                        else -> config.error("'kind' must be 'main' or 'test'")
                    }
                    scope(name, kind) {
                        java(*config.strings("java").toTypedArray())
                        kotlin(*config.strings("kotlin").toTypedArray())
                        resources(*config.strings("resources").toTypedArray())
                    }
                }
            }
            for ((name, raw) in document.mapping("tasks").values) {
                val task = document.mapping(raw, "tasks.$name")
                task.checkKeys("type", "depends", "description", "group", "inputs")
                val type = taskType(module.project, parent, task.string(task.values["type"], "type"))
                TaskDeclaration.at(document.file, document.taskLines[name]) {
                    val registration = module.tasksPlugin.DSL.register(
                        name, type, null, task.strings("depends").toMutableList<Any?>(),
                        task.optionalString("description"), task.optionalString("group"), null
                    )
                    val taskSpec = checkNotNull(registration.taskSpec)
                    for ((key, value) in task.mapping("inputs").values) {
                        taskSpec.setTypedInput(key, input(module, value, 0))
                    }
                    taskSpec.postBind()
                }
            }
        }
    }

    private fun input(module: Module, value: Any?, depth: Int): Any? {
        require(depth < 64) { "YAML input is recursive or exceeds 64 levels" }
        return when (value) {
            is TaskReference -> {
                val path = TaskPath.parse(module, value.path)
                require(path.path != null) { "Invalid task reference '${value.path}'" }
                module.project.moduleRegistry.getTaskInstance(path.fullPath)
            }
            is DirectoryReference -> DirectoryBuilder(module, value.path)
            is FilesReference -> ProductsBuilder(module).includeDir(value.path)
            is List<*> -> value.map { input(module, it, depth + 1) }.toMutableList()
            else -> value
        }
    }

    private fun taskType(project: Project, parent: ClassLoader, name: String): Class<out AbstractTask> {
        val type = if ('.' in name) parent.loadClass(name).asSubclass(AbstractTask::class.java)
        else project.preimportedTasks.singleOrNull { it.simpleName == name }
            ?: throw YABuildException("Unknown or ambiguous task type '$name'")
        if (!type.isAnnotationPresent(Task::class.java)) throw YABuildException("Type '$name' is missing @Task")
        return type
    }

    private fun readFiles(entry: File, read: (Document) -> Unit) {
        for (relative in ConfigurationReader.readIncludes(entry, emptyList())) {
            val file = entry.absoluteFile.parentFile.resolve(relative)
            try {
                val options = LoaderOptions().apply { isAllowDuplicateKeys = false }
                val node = file.reader(Charsets.UTF_8).use { YamlParser(options).compose(it) } ?: continue
                val mapping = node as? MappingNode ?: throw YABuildException("Expected a mapping")
                val constructor = ConfigurationConstructor(options)
                val taskEntries = mapping.value.firstOrNull { (it.keyNode as? ScalarNode)?.value == "tasks" }
                    ?.valueNode as? MappingNode
                val lines = taskEntries?.value.orEmpty().mapNotNull { item ->
                    val key = item.keyNode as? ScalarNode ?: return@mapNotNull null
                    key.value to (key.startMark.line + 1)
                }.toMap()
                val document = Document(file, emptyMap()).mapping(constructor.read(mapping), file.name)
                read(Document(file, document.values, lines))
            } catch (error: Exception) {
                throw YABuildException("Invalid YAML configuration in $file: ${error.message}", error)
            }
        }
    }

    private data class TaskReference(val path: String)
    private data class DirectoryReference(val path: String)
    private data class FilesReference(val path: String)

    private class ConfigurationConstructor(options: LoaderOptions) : SafeConstructor(options) {
        init {
            isAllowDuplicateKeys = false
            scalar("!task", ::TaskReference)
            scalar("!dir", ::DirectoryReference)
            scalar("!files", ::FilesReference)
        }

        fun read(node: MappingNode): Any = constructDocument(node)

        private fun scalar(tag: String, factory: (String) -> Any) {
            yamlConstructors[Tag(tag)] = object : AbstractConstruct() {
                override fun construct(node: Node): Any {
                    if (node !is ScalarNode || node.value.isBlank()) throw YABuildException("$tag requires a path")
                    return factory(node.value)
                }
            }
        }
    }

    private class Document(val file: File, val values: Map<String, Any?>, val taskLines: Map<String, Int> = emptyMap()) {
        fun error(message: String): Nothing = throw YABuildException(message)

        fun checkKeys(vararg allowed: String) {
            values.keys.firstOrNull { it !in allowed }?.let { error("Unknown key '$it'") }
        }

        fun string(value: Any?, name: String): String =
            value as? String ?: error("'$name' must be a string")

        fun optionalString(name: String): String? = values[name]?.let { string(it, name) }

        fun strings(name: String): List<String> = when (val value = values[name]) {
            null -> emptyList()
            is List<*> -> value.map { string(it, name) }
            else -> listOf(string(value, name))
        }

        fun mapping(name: String): Document = mapping(values[name] ?: emptyMap<String, Any?>(), name)

        fun mapping(value: Any?, name: String): Document {
            val map = value as? Map<*, *> ?: error("'$name' must be a mapping")
            return Document(file, map.entries.associate { (key, item) -> string(key, name) to item })
        }
    }
}
