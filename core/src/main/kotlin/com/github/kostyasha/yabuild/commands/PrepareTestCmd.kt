package com.github.kostyasha.yabuild.commands

import com.fasterxml.jackson.databind.ObjectMapper
import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.IdeApplicationTask
import com.github.kostyasha.yabuild.api.IdeTestTask
import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.TaskResult
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.isolation.withContextLoader
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.graph.GraphTaskNode
import com.github.kostyasha.yabuild.logging.ConsoleBuildLogger
import java.io.OutputStreamWriter
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.Callable
import picocli.CommandLine

@CommandLine.Command(name = "prepare-test", mixinStandardHelpOptions = true,
    description = ["Compile the test sources for an external runner and write its classpath"])
internal class PrepareTestCmd : Callable<Int> {
    @CommandLine.Option(names = ["-p", "--projectPath"], description = ["Project root"])
    private var projectPath = ""

    private class TestSelection {
        @CommandLine.Option(names = ["--source"], required = true, description = ["Test source file"])
        var source: Path? = null

        @CommandLine.Option(names = ["--module-dir"], required = true, description = ["Module directory (repeatable)"])
        var modules: List<Path> = emptyList()
    }

    @CommandLine.ArgGroup(multiplicity = "1")
    private lateinit var selection: TestSelection

    @CommandLine.Option(names = ["--output-dir"], required = true, description = ["New directory for classes and classpath.json"])
    private lateinit var output: Path

    override fun call(): Int {
        val destination = output.toAbsolutePath().normalize()
        ConsoleBuildLogger(OutputStreamWriter(System.out, Charsets.UTF_8), false).use { logger ->
            withLoadedProject(projectPath, logger) { project ->
                val tasks = project.ideTasks<IdeTestTask>()
                val selected = selection.source?.let { source ->
                    val file = source.toRealPath()
                    if (!Files.isRegularFile(file)) throw YABuildException("Expected a test source file: $file")
                    val (node, task) = findSourceTask(file, tasks, "test") { (it as IdeTestTask).testSourceRoots() }
                    mapOf(node to task)
                } ?: run {
                    val modules = selection.modules.map { it.toRealPath() }.toSet()
                    tasks.filterValues { task -> task.getModule().dir("").toPath().toRealPath() in modules }
                }
                if (selected.isEmpty()) throw YABuildException("No YABuild test tasks in the selected modules")
                project.buildIdeDependencies(project.prerequisites(selected.keys))
                Files.createDirectories(destination)
                val classes = Files.createDirectory(destination.resolve("classes"))
                val classpath = selected.values.flatMapIndexed { index, task ->
                    val output = if (selected.size == 1) classes else Files.createDirectory(classes.resolve(index.toString()))
                    withContextLoader(task.executionLoader) {
                        project.fieldsInitializer.initializeFields(task)
                        (task as IdeTestTask).prepareTestClasspath(output)
                    }
                }
                Files.writeString(destination.resolve("classpath.json"), ObjectMapper().writeValueAsString(classpath.paths()),
                    StandardOpenOption.CREATE_NEW)
            }
        }
        return CommandLine.ExitCode.OK
    }
}

@CommandLine.Command(name = "prepare-application", mixinStandardHelpOptions = true,
    description = ["Build the JAR for an application source file and write its runtime classpath"])
internal class PrepareApplicationCmd : Callable<Int> {
    @CommandLine.Option(names = ["-p", "--projectPath"], description = ["Project root"])
    private var projectPath = ""

    @CommandLine.Option(names = ["--source"], required = true, description = ["Application source file"])
    private lateinit var source: Path

    @CommandLine.Option(names = ["--output-dir"], required = true, description = ["Directory for classpath.json"])
    private lateinit var output: Path

    override fun call(): Int {
        val file = source.toRealPath()
        if (!Files.isRegularFile(file)) throw YABuildException("Expected an application source file: $file")
        ConsoleBuildLogger(OutputStreamWriter(System.out, Charsets.UTF_8), false).use { logger ->
            withLoadedProject(projectPath, logger) { project ->
                val (node, task) = findSourceTask(file, project.ideTasks<IdeApplicationTask>(), "application") {
                    (it as IdeApplicationTask).ideApplicationSourceRoots()
                }
                if (project.startTask(node.fullPath).result == TaskResult.FAIL) {
                    throw YABuildException("Could not build the application JAR ${node.fullPath}")
                }
                val jar = (task.output as? Product)?.srcFile
                    ?: throw YABuildException("Task ${node.fullPath} did not produce an application JAR")
                if (!jar.isFile) throw YABuildException("Application JAR is missing: $jar")
                val bundled = linkedSetOf(jar.toPath())
                val queue = ArrayDeque(listOf(task))
                val visited = mutableSetOf<String>()
                while (queue.isNotEmpty()) {
                    val next = queue.removeFirst()
                    if (!visited.add(next.getFullPath()) || next !is IdeApplicationTask) continue
                    withContextLoader(next.executionLoader) {
                        bundled.addAll(next.ideApplicationLibraries())
                        next.ideApplicationClasspathTasks().mapTo(queue, project.moduleRegistry::getTask)
                    }
                }
                Files.createDirectories(output)
                Files.writeString(output.resolve("classpath.json"), ObjectMapper().writeValueAsString(bundled.paths()),
                    StandardOpenOption.CREATE_NEW)
            }
        }
        return CommandLine.ExitCode.OK
    }
}

@CommandLine.Command(name = "test-classpaths", mixinStandardHelpOptions = true,
    description = ["Write the libraries used to compile each module's tests"])
internal class TestClasspathsCmd : Callable<Int> {
    @CommandLine.Option(names = ["-p", "--projectPath"], description = ["Project root"])
    private var projectPath = ""

    @CommandLine.Option(names = ["--output-file"], required = true, description = ["JSON file for module classpaths"])
    private lateinit var output: Path

    override fun call(): Int {
        ConsoleBuildLogger(OutputStreamWriter(System.out, Charsets.UTF_8), false).use { logger ->
            withLoadedProject(projectPath, logger) { project ->
                val tasks = project.ideTasks<IdeTestTask>()
                project.buildIdeDependencies(project.prerequisites(tasks.keys))
                val classpaths = project.classpaths(tasks.values) { (it as IdeTestTask).ideTestLibraries() }
                Files.writeString(output, ObjectMapper().writeValueAsString(classpaths))
            }
        }
        return CommandLine.ExitCode.OK
    }
}

@CommandLine.Command(name = "jvm-classpaths", mixinStandardHelpOptions = true,
    description = ["Write the main and test libraries for each JVM module"])
internal class JvmClasspathsCmd : Callable<Int> {
    @CommandLine.Option(names = ["-p", "--projectPath"], description = ["Project root"])
    private var projectPath = ""

    @CommandLine.Option(names = ["--output-file"], required = true, description = ["JSON file for module classpaths"])
    private lateinit var output: Path

    override fun call(): Int {
        ConsoleBuildLogger(OutputStreamWriter(System.out, Charsets.UTF_8), false).use { logger ->
            withLoadedProject(projectPath, logger) { project ->
                val tests = project.ideTasks<IdeTestTask>()
                val applications = project.ideTasks<IdeApplicationTask>().values.filter {
                    withContextLoader(it.executionLoader) { (it as IdeApplicationTask).ideApplicationSourceRoots().isNotEmpty() }
                }
                val dependencies = applications.flatMap {
                    withContextLoader(it.executionLoader) { (it as IdeApplicationTask).ideApplicationClasspathTasks() }
                }.toSet()
                val registered = project.mGraph.graph.vertexSet().associateBy { it.fullPath }
                val mainPrerequisites = dependencies.map {
                    registered[it] ?: throw YABuildException("Unknown application classpath task: $it")
                }
                project.buildIdeDependencies(project.prerequisites(tests.keys) + mainPrerequisites)
                val classpaths = buildMap {
                    put("main", project.classpaths(applications) { (it as IdeApplicationTask).ideApplicationLibraries() })
                    put("test", project.classpaths(tests.values) { (it as IdeTestTask).ideTestLibraries() })
                    val directories = project.moduleDirectories()
                    if (directories.isNotEmpty()) put("moduleDirectories", directories)
                }
                Files.writeString(output, ObjectMapper().writeValueAsString(classpaths))
            }
        }
        return CommandLine.ExitCode.OK
    }
}

private inline fun <reified T> Project.ideTasks(): Map<GraphTaskNode, AbstractTask> =
    mGraph.graph.vertexSet().sortedBy { it.fullPath }.mapNotNull { node ->
        val instance = moduleRegistry.getTaskInstance(node.fullPath)
        if (instance.taskClass?.let(T::class.java::isAssignableFrom) != true) return@mapNotNull null
        node to instance.task
    }.toMap()

private fun findSourceTask(file: Path, tasks: Map<GraphTaskNode, AbstractTask>, kind: String,
                           roots: (AbstractTask) -> List<Path>): Pair<GraphTaskNode, AbstractTask> {
    val matches = tasks.mapNotNull { (node, task) ->
        val depth = withContextLoader(task.executionLoader) {
            roots(task).mapNotNull { root ->
                val path = root.toAbsolutePath().normalize()
                val realPath = if (Files.exists(path)) path.toRealPath() else path
                realPath.nameCount.takeIf { file.startsWith(realPath) }
            }.maxOrNull()
        }
        depth?.let { Triple(node, task, it) }
    }
    val maxDepth = matches.maxOfOrNull { it.third }
    val closest = matches.filter { it.third == maxDepth }
    if (closest.isEmpty()) throw YABuildException("No YABuild $kind task owns $file")
    if (closest.size != 1) {
        throw YABuildException("More than one YABuild $kind task owns $file: " +
            closest.joinToString { it.first.fullPath })
    }
    val (node, task) = closest.single()
    return node to task
}

private fun Project.prerequisites(tasks: Collection<GraphTaskNode>): List<GraphTaskNode> =
    tasks.flatMap(mGraph.graph::outgoingEdgesOf).map(mGraph.graph::getEdgeTarget)

private fun Project.buildIdeDependencies(roots: Collection<GraphTaskNode>) {
    if (roots.isEmpty()) return
    val plan = planForGraph(mGraph.getSubGraphForTasks(roots.distinct()))
    if (executePlan(plan).result == TaskResult.FAIL) throw YABuildException("Could not build the IDE classpath dependencies")
}

private fun Project.classpaths(tasks: Collection<AbstractTask>, libraries: (AbstractTask) -> List<Path>) =
    tasks.groupBy { it.getModule().getFullPath() }.mapValues { (_, entries) ->
        entries.flatMap { task ->
            withContextLoader(task.executionLoader) {
                // Executed prerequisites already have their configured values bound to the task.
                fieldsInitializer.initializeFields(task)
                libraries(task)
            }
        }.paths()
    }

private fun Collection<Path>.paths() = map { it.toAbsolutePath().normalize().toString() }.distinct()
