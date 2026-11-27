package com.github.kostyasha.yabuild.commands

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.SelectableTestTask
import com.github.kostyasha.yabuild.api.TaskResult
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
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.Callable
import picocli.CommandLine

@CommandLine.Command(name = "build", mixinStandardHelpOptions = true, description = ["Starts build of selected task"])
open class BuildCmd : Callable<Int> {
    @CommandLine.Parameters(arity = "0..1", description = ["Full path of a task (optional with --rerun)."])
    private var taskPath: String? = null

    @CommandLine.Option(names = ["--rerun"], split = ",(?=//)", paramLabel = "TASK[,TASK...]",
        description = ["Reset the saved state of these tasks and run them. Repeatable. Dependencies use normal cache checks."])
    private var rerunPaths = linkedSetOf<String>()

    @CommandLine.Option(names = ["--always-run"], split = ",(?=//)", paramLabel = "TASK[,TASK...]",
        description = ["Run these tasks whenever they are in the selected plan. Repeatable."])
    private var alwaysRunPaths = linkedSetOf<String>()

    @CommandLine.Option(names = ["--test-id"], paramLabel = "ID",
        description = ["Run only the specified test in the target test task."])
    private var testId: String? = null

    @CommandLine.Option(names = ["-p", "--projectPath"], description = ["Project root"])
    private var projectPath = ""

    @CommandLine.Option(names = ["--explain"], description = ["Show why each task runs or is up to date"])
    private var explain = false

    @CommandLine.Option(
        names = ["-j", "--jobs"],
        paramLabel = "N",
        description = ["Maximum parallel tasks (default: 1, sequential)"]
    )
    private var jobs = 1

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
        if (taskPath == null && rerunPaths.isEmpty()) {
            throw CommandLine.ParameterException(spec.commandLine(), "Specify a task path or --rerun TASK")
        }
        if (testId?.let { taskPath == null || rerunPaths.isNotEmpty() || it.isBlank() || it.lineSequence().count() != 1 } == true) {
            throw CommandLine.ParameterException(spec.commandLine(), "--test-id requires a test ID and one task path without --rerun")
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
            val project =
                Project(File(projectPath).absoluteFile, logger)
            project.logln("Running task: ", (listOfNotNull(taskPath) + rerunPaths).distinct().joinToString())
            if (jobs > 1) project.setBuildPlanExecutor(
                ParallelBuildPlanExecutor(
                    project.taskExecutor,
                    jobs
                )
            )
            project.taskExecutor.setExplain(explain)
            try {
                project.loadProject()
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
            val path = requireNotNull(taskPath)
            val task = project.moduleRegistry.getTask(path) as? SelectableTestTask
                ?: throw CommandLine.ParameterException(spec.commandLine(), "Task $path does not support --test-id")
            task.selectTest(id)
        }
        if (rerunPaths.isEmpty()) return project.startTask(taskPath)

        val registered = project.mGraph.graph.vertexSet().associateBy { it.fullPath }
        val roots = (rerunPaths + listOfNotNull(taskPath)).map { path ->
            registered[path] ?: throw CommandLine.ParameterException(spec.commandLine(), "Unknown task: $path")
        }
        val plan = project.planForGraph(project.mGraph.getSubGraphForTasks(roots))
        project.taskExecutor.rerunTaskPaths = rerunPaths.toSet()
        return project.executePlan(plan)
    }
}
