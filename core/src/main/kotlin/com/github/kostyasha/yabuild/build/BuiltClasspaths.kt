package com.github.kostyasha.yabuild.build

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.TaskPath
import com.github.kostyasha.yabuild.api.TaskResult
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.module.AllModulesSpecLoader
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.graph.GraphTaskNode
import com.github.kostyasha.yabuild.graph.TasksGraph
import java.net.URL

/** Builds the classpaths needed while modules are still being configured. */
internal class BuiltClasspaths(private val project: Project) {
    private val completed = mutableMapOf<String, List<URL>>()

    fun resolve(consumer: Module, producer: TaskPath): List<URL> {
        val target = producer.fullPath
        synchronized(completed) { completed[target]?.let { return it } }

        // Load only the producer's prerequisite tasks. Other modules may still be registering tasks.
        val graph = TasksGraph()
        val loader = AllModulesSpecLoader(project)
        fun visit(node: GraphTaskNode) {
            if (!graph.graph.addVertex(node)) return
            val path = requireNotNull(node.modulePath)
            if (path != consumer.getPath()) loader.loadModuleSpecsForTask(path)
            val module = project.moduleRegistry.getOrCreateModule(path)
            val spec = module.tasksPlugin.taskInstances[node.taskName]?.taskSpec
                ?: throw YABuildException("Task ${node.fullPath} must be registered before building classpath $target")
            for (dependency in spec.depends) {
                val dep = GraphTaskNode.newTaskVertexdepends(path, dependency)
                visit(dep)
                graph.graph.addEdge(node, dep)
            }
        }

        visit(GraphTaskNode(producer.path, producer.taskName))
        graph.checkCycles()
        // Producers can share mutable task instances. Serialize their builds, outside module loading.
        return synchronized(completed) {
            completed.getOrPut(target) {
                val plan = project.planForGraph(graph.graph)
                project.getBuildPlanExecutor().execute(plan)
                if (plan.result == TaskResult.FAIL) throw YABuildException("Failed to build classpath from $target")
                val products = when (val output = plan.lastTask.output) {
                    is Product -> listOf(output)
                    is ProductsProvider -> output.get()
                    else -> throw YABuildException("Classpath task $target must return Product or ProductsProvider")
                }
                if (products.isEmpty()) throw YABuildException("Classpath task $target returned an empty classpath")
                products.map { product ->
                    val file = product.srcFile
                    if (!file.exists()) throw YABuildException("Classpath entry from $target is missing: $file")
                    file.toURI().toURL()
                }.distinct()
            }
        }
    }
}
