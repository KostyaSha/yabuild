package com.github.kostyasha.yabuild.commands

import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.SelectableTestTask
import com.github.kostyasha.yabuild.api.TaskResult
import com.github.kostyasha.yabuild.api.io.StringProvider
import com.github.kostyasha.yabuild.api.io.StringsProvider
import com.github.kostyasha.yabuild.build.BuildPlan
import com.github.kostyasha.yabuild.build.ParallelBuildPlanExecutor
import com.github.kostyasha.yabuild.build.failureEvent
import com.github.kostyasha.yabuild.exceptions.taskInputCause
import com.github.kostyasha.yabuild.logging.BuildEvent
import com.github.kostyasha.yabuild.logging.BuildConsoleAppender
import com.github.kostyasha.yabuild.logging.BuildEventWriter
import com.github.kostyasha.yabuild.logging.BuildLogger
import com.github.kostyasha.yabuild.logging.ConsoleBuildLogger
import com.github.kostyasha.yabuild.logging.ConsoleMode
import java.io.File
import java.io.OutputStreamWriter
import java.io.Writer
import java.lang.reflect.Modifier
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.Callable
import java.util.concurrent.TimeUnit
import org.apache.commons.lang3.ClassUtils
import org.apache.commons.lang3.reflect.FieldUtils
import picocli.CommandLine

@CommandLine.Command(name = "build", mixinStandardHelpOptions = true, description = ["Build the selected tasks"])
open class BuildCmd : Callable<Int> {
    @CommandLine.Parameters(arity = "0..*", paramLabel = "TASK", description = ["Full paths of the tasks to build."])
    private var taskPaths = linkedSetOf<String>()

    @CommandLine.Option(names = ["--always-run"], split = ",(?=//)", paramLabel = "TASK[,TASK...]",
        description = ["Force these tasks within the build plan. If no targets are specified, build these tasks. Repeatable."])
    private var alwaysRunPaths = linkedSetOf<String>()

    private val targets get() = taskPaths.ifEmpty { alwaysRunPaths }

    @CommandLine.Option(names = ["--test-id"], paramLabel = "ID",
        description = ["Run only the specified test in the target test task."])
    private var testId: String? = null

    @CommandLine.Option(names = ["--input"], paramLabel = "//MODULE:TASK.FIELD=VALUE",
        description = ["Override a task input for this build. Repeatable."])
    private var inputOverrides = mutableListOf<String>()

    @CommandLine.Option(names = ["-p", "--projectPath"], description = ["Project root"])
    private var projectPath = ""

    @CommandLine.Option(names = ["--explain"], description = ["Show why each task runs or is up to date"])
    private var explain = false

    @CommandLine.Option(
        names = ["-j", "--jobs"],
        paramLabel = "N",
        description = ["Maximum parallel tasks (default: available processors). Use 1 for sequential execution."]
    )
    private var jobs = Runtime.getRuntime().availableProcessors()

    @CommandLine.Option(names = ["--console"], description = ["Console output: \${COMPLETION-CANDIDATES} (default: auto)"])
    private var console = ConsoleMode.auto

    @CommandLine.Option(
        names = ["--log-file"],
        paramLabel = "PATH",
        description = ["Append plain build output to this UTF-8 file"]
    )
    private var logFile: Path? = null

    @CommandLine.Option(names = ["--events-file"], paramLabel = "PATH", description = ["Stream build events as UTF-8 JSON Lines to this file"])
    private var eventsFile: Path? = null

    @CommandLine.Spec
    private lateinit var spec: CommandLine.Model.CommandSpec

    @Throws(java.lang.Exception::class)
    override fun call(): Int {
        if (jobs < 1) throw CommandLine.ParameterException(spec.commandLine(), "--jobs must be positive")
        if (targets.isEmpty()) {
            throw CommandLine.ParameterException(spec.commandLine(), "Specify a task path or --always-run TASK")
        }
        if (testId?.let { targets.size != 1 || it.isBlank() || it.lineSequence().count() != 1 } == true) {
            throw CommandLine.ParameterException(spec.commandLine(), "--test-id requires a test ID and one build target")
        }
        val interactive = console.interactive(
            System.console() != null,
            System.getenv("CI"),
            System.getenv("TERM")
        )
        val writer = if (logFile == null) null else Files.newBufferedWriter(
            logFile, StandardCharsets.UTF_8,
            StandardOpenOption.CREATE, StandardOpenOption.APPEND
        )
        writer.use { file ->
            val eventsPath = eventsFile
            if (eventsPath == null) {
                ConsoleBuildLogger(OutputStreamWriter(System.out, StandardCharsets.UTF_8), interactive, file).use {
                    return build(it)
                }
            }
            if (file != null && Files.exists(eventsPath) && Files.isSameFile(logFile, eventsPath)) {
                throw CommandLine.ParameterException(spec.commandLine(), "--events-file and --log-file must use separate files")
            }
            Files.newBufferedWriter(eventsPath).use { stream ->
                if (file == null) {
                    val events = BuildEventWriter(stream)
                    return build(events, events)
                }
                ConsoleBuildLogger(Writer.nullWriter(), false, file).use { plain ->
                    val events = BuildEventWriter(stream, plain)
                    return build(events, events)
                }
            }
        }
    }

    private fun build(logger: BuildLogger, events: BuildEventWriter? = null): Int {
        BuildConsoleAppender.bind(logger).use {
            val loadStarted = System.nanoTime()
            val project =
                Project(File(projectPath).absoluteFile, logger)
            if (jobs > 1) project.setBuildPlanExecutor(
                ParallelBuildPlanExecutor(
                    project.taskExecutor,
                    jobs
                )
            )
            project.taskExecutor.setExplain(explain)
            try {
                project.loadProject()
                val loadMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - loadStarted)
                project.logln("Project load time: ", loadMillis, " ms")
                project.logln("Running task: ", targets.joinToString())
                events?.tasks(project.taskDeclarations())
                val plan = runTasks(project)
                if (plan.result != TaskResult.FAIL) return CommandLine.ExitCode.OK
                logger.emit(BuildEvent.Message(null, "Build failed!", isError = true))
            } catch (e: java.lang.RuntimeException) {
                e.taskInputCause()?.let {
                    logger.emit(it.failureEvent())
                    return CommandLine.ExitCode.SOFTWARE
                }
                logger.emit(BuildEvent.Message(null, "Build failed: $e", isError = true))
                throw e
            } finally {
                project.printStream.flush()
                project.close()
            }
            return CommandLine.ExitCode.SOFTWARE
        }
    }

    private fun runTasks(project: Project): BuildPlan {
        project.taskExecutor.alwaysRunTaskPaths = alwaysRunPaths.toSet()
        testId?.let { id ->
            val path = targets.single()
            val task = project.moduleRegistry.getTask(path) as? SelectableTestTask
                ?: throw CommandLine.ParameterException(spec.commandLine(), "Task $path does not support --test-id")
            task.selectTest(id)
        }
        val plan = if (taskPaths.size == 1) {
            project.createBuildPlan(taskPaths.single())
        } else {
            val registered = project.mGraph.graph.vertexSet().associateBy { it.fullPath }
            val roots = targets.map { path ->
                registered[path] ?: throw CommandLine.ParameterException(spec.commandLine(), "Unknown task: $path")
            }
            project.planForGraph(project.mGraph.getSubGraphForTasks(roots))
        }
        applyInputOverrides(plan)
        return project.executePlan(plan)
    }

    private fun applyInputOverrides(plan: BuildPlan) {
        if (inputOverrides.isEmpty()) return
        val tasks = plan.buildOrder.associateBy { it.getFullPath() }
        for (argument in inputOverrides) {
            val separator = argument.indexOf('=')
            val name = argument.substringBefore('=')
            val taskSeparator = name.lastIndexOf(':')
            val fieldSeparator = name.lastIndexOf('.')
            if (separator < 0 || !name.startsWith("//") || taskSeparator < 2 ||
                fieldSeparator <= taskSeparator + 1 || fieldSeparator == name.lastIndex
            ) {
                throw inputError("Expected --input //MODULE:TASK.FIELD=VALUE")
            }
            val path = name.substring(0, fieldSeparator)
            val fieldName = name.substring(fieldSeparator + 1)
            val task = tasks[path] ?: throw inputError("Task $path is not in this build plan")
            val field = FieldUtils.getField(task.javaClass, fieldName, true)
                ?.takeIf { it.isAnnotationPresent(Input::class.java) &&
                    !Modifier.isStatic(it.modifiers) && !Modifier.isFinal(it.modifiers) }
                ?: throw inputError("$name is not a configurable task input")
            val value = parseInputValue(name, field.type, argument.substring(separator + 1))
            task.otherProperties = task.otherProperties.orEmpty().toMutableMap().apply { put(fieldName, value) }
        }
    }

    private fun parseInputValue(name: String, fieldType: Class<*>, text: String): Any {
        val type = ClassUtils.primitiveToWrapper(fieldType)
        val value = when (type) {
            String::class.java, StringProvider::class.java, StringsProvider::class.java -> text
            java.lang.Boolean::class.java -> text.toBooleanStrictOrNull()
            java.lang.Byte::class.java -> text.toByteOrNull()
            java.lang.Short::class.java -> text.toShortOrNull()
            java.lang.Integer::class.java -> text.toIntOrNull()
            java.lang.Long::class.java -> text.toLongOrNull()
            java.lang.Float::class.java -> text.toFloatOrNull()
            java.lang.Double::class.java -> text.toDoubleOrNull()
            else -> {
                if (!type.isEnum) throw inputError("$name has unsupported CLI input type ${type.typeName}")
                type.enumConstants.firstOrNull { (it as Enum<*>).name == text }
            }
        }
        return value ?: throw inputError("$name expects a value of type ${type.simpleName}")
    }

    private fun inputError(message: String) = CommandLine.ParameterException(spec.commandLine(), message)
}
