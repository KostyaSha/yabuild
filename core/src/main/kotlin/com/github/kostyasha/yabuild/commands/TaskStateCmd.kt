package com.github.kostyasha.yabuild.commands

import com.fasterxml.jackson.databind.ObjectMapper
import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.TaskPath
import com.github.kostyasha.yabuild.api.io.DirectoryProvider
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.io.StringProvider
import com.github.kostyasha.yabuild.api.io.StringsProvider
import com.github.kostyasha.yabuild.api.isolation.withContextLoader
import com.github.kostyasha.yabuild.logging.ConsoleBuildLogger
import java.io.File
import java.io.IOException
import java.io.ObjectStreamClass
import java.io.OutputStreamWriter
import java.lang.reflect.Array
import java.math.BigDecimal
import java.math.BigInteger
import java.nio.file.Files
import java.nio.file.Path
import java.util.HexFormat
import java.util.IdentityHashMap
import java.util.concurrent.Callable
import org.apache.commons.lang3.reflect.FieldUtils
import picocli.CommandLine

@CommandLine.Command(name = "task-state", mixinStandardHelpOptions = true, description = ["Show a task's saved inputs and output"])
open class TaskStateCmd : Callable<Int> {
    @CommandLine.Parameters(paramLabel = "TASK", description = ["Full path of the task to inspect"])
    private lateinit var taskPath: String

    @CommandLine.Option(names = ["-p", "--projectPath"], description = ["Project root"])
    private var projectPath = ""

    @CommandLine.Option(names = ["--output-file"], paramLabel = "PATH", description = ["Write the snapshot as UTF-8 JSON"])
    private var outputFile: Path? = null

    @CommandLine.Spec
    private lateinit var spec: CommandLine.Model.CommandSpec

    override fun call(): Int {
        val cli = spec.commandLine()
        val report = ConsoleBuildLogger(OutputStreamWriter(System.err, Charsets.UTF_8), false).use { logger ->
            withLoadedProject(projectPath, logger) { project ->
                if (project.mGraph.graph.vertexSet().none { it.fullPath == taskPath }) {
                    throw CommandLine.ParameterException(cli, "Unknown task: $taskPath")
                }
                val task = project.moduleRegistry.getTask(taskPath)
                withContextLoader(task.executionLoader) {
                    val state = try {
                        task.loadState()
                    } catch (e: IOException) {
                        cli.err.println("Could not read saved state for $taskPath: ${e.message}")
                        return@withContextLoader null
                    } catch (e: ClassNotFoundException) {
                        cli.err.println("Could not load a saved value for $taskPath: ${e.message}")
                        return@withContextLoader null
                    }
                    val preview = StatePreview()
                    val fields = FieldUtils.getFieldsListWithAnnotation(task.javaClass, Input::class.java)
                        .associateBy { it.name }
                    val inputs = state?.inputs?.toSortedMap()
                    mapOf(
                        "task" to taskPath,
                        "saved" to (state != null),
                        "inputs" to inputs?.mapValues { preview.format(it.value) },
                        "inputTypes" to inputs?.mapValues { (name, value) ->
                            fields[name]?.genericType?.typeName ?: value?.javaClass?.name
                        },
                        "taskProducts" to inputs?.mapNotNull { (name, value) ->
                            val storedPaths = state?.inputProductTasks?.get(name)
                            if (storedPaths != null && value is ProductsProvider) {
                                return@mapNotNull name to TaskProducts(storedPaths, preview.format(value), false)
                            }
                            if (fields[name]?.getAnnotation(Input::class.java)?.taskPaths != true) return@mapNotNull null
                            val paths = (value as? Collection<*>)?.filterIsInstance<String>().orEmpty()
                                .map { TaskPath.parse(task.getModule(), it) }
                            name to TaskProducts(paths.map { it.fullPath },
                                preview.format(paths.flatMap { savedProducts(task, it) }), true)
                        }?.toMap(),
                        "output" to preview.format(state?.output)
                    )
                }
            }
        } ?: return CommandLine.ExitCode.SOFTWARE
        val json = ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(report)
        val path = outputFile
        if (path != null) Files.writeString(path, json + "\n") else cli.out.println(json)
        return CommandLine.ExitCode.OK
    }

    private data class TaskProducts(val tasks: List<String>, val products: Any?, val fromProducerState: Boolean)

    private fun savedProducts(consumer: AbstractTask, path: TaskPath): List<Product> {
        val project = consumer.getModule().project
        val producer = path.path?.let(project.moduleRegistry.allModules::get)
            ?.tasksPlugin?.taskInstances?.let { tasks -> path.taskName?.let(tasks::get) }?.task
        val saved = if (producer == null) null else try {
            withContextLoader(producer.executionLoader) { producer.loadState() }
        } catch (_: IOException) {
            null
        } catch (_: ClassNotFoundException) {
            null
        }
        return when (val output = saved?.output) {
            is Product -> listOf(output)
            is ProductsProvider -> output.savedProducts.orEmpty()
            is Collection<*> -> output.filterIsInstance<Product>()
            else -> emptyList()
        }
    }
}

/** Project only saved values to JSON. In particular, providers must not rebuild or resolve their values. */
private class StatePreview {
    private val active = IdentityHashMap<Any, Unit>()

    fun format(value: Any?): Any? {
        if (value == null) return null
        if (active.containsKey(value)) return "<circular reference>"
        if (active.size >= 32) return "<maximum preview depth>"
        active[value] = Unit
        try {
            return when (value) {
                is String, is Boolean, is Byte, is Short, is Int, is Long, is Float, is Double,
                is BigInteger, is BigDecimal -> value
                is Char -> value.toString()
                is Enum<*> -> value.name
                is File -> value.path
                is StringProvider -> value.value
                is StringsProvider -> format(value.get())
                is DirectoryProvider -> value.savedPath
                is ProductsProvider -> format(value.savedProducts)
                is Product -> linkedMapOf(
                    "source" to value.src,
                    "destination" to value.dst,
                    "mtime" to value.getMTime(),
                    "modifiedAt" to value.modifiedAt?.toString(),
                    "size" to value.fileSize,
                    "digest" to value.digest?.let(HexFormat.of()::formatHex),
                    "metadata" to format(value.getMeta())
                )
                is Map<*, *> -> if (value.keys.all { it is String }) {
                    value.entries.associate { (key, entry) -> key as String to format(entry) }
                } else {
                    value.entries.map { (key, entry) -> mapOf("key" to format(key), "value" to format(entry)) }
                }
                is Collection<*> -> value.map(::format)
                else -> if (value.javaClass.isArray) {
                    List(Array.getLength(value)) { format(Array.get(value, it)) }
                } else savedObject(value)
            }
        } finally {
            active.remove(value)
        }
    }

    private fun savedObject(value: Any): Map<String, Any?> {
        val type: Class<*> = value.javaClass
        val fields = linkedMapOf<String, Any?>()
        for (owner in generateSequence(type) { it.superclass }) {
            for (savedField in ObjectStreamClass.lookup(owner)?.fields.orEmpty()) {
                val name = savedField.name
                val key = if (name in fields) "${owner.name}.$name" else name
                val field = runCatching { owner.getDeclaredField(name) }.getOrNull()
                fields[key] = if (field != null && field.trySetAccessible()) {
                    format(field.get(value))
                } else "<unavailable>"
            }
        }
        return mapOf("type" to type.name, "fields" to fields)
    }
}
