package com.github.kostyasha.yabuild.graph

import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.mxgraph.layout.hierarchical.mxHierarchicalLayout
import com.mxgraph.layout.mxIGraphLayout
import com.mxgraph.model.mxICell
import com.mxgraph.util.mxCellRenderer
import java.awt.Color
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.io.IOException
import java.io.PrintStream
import java.io.PrintWriter
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.HashSet
import java.util.function.Function
import javax.imageio.ImageIO
import org.jgrapht.Graph
import org.jgrapht.alg.cycle.CycleDetector
import org.jgrapht.ext.JGraphXAdapter
import org.jgrapht.graph.AbstractGraph
import org.jgrapht.graph.AsSubgraph
import org.jgrapht.graph.SimpleDirectedGraph
import org.jgrapht.nio.Attribute
import org.jgrapht.nio.AttributeType
import org.jgrapht.nio.DefaultAttribute
import org.jgrapht.nio.dot.DOTExporter
import org.jgrapht.nio.graphml.GraphMLExporter
import org.jgrapht.traverse.TopologicalOrderIterator
import org.slf4j.Logger
import org.slf4j.LoggerFactory

open class TasksGraph() {
    open val graph: SimpleDirectedGraph<GraphTaskNode, GraphTaskEdge> =
        SimpleDirectedGraph<GraphTaskNode, GraphTaskEdge>(GraphTaskEdge::class.java)
    private var tasksOrder: ArrayList<GraphTaskNode>? = null

    @Synchronized
    open fun fillVertexes(modulePath: String?, module: Module) {
        // define tasks itself
        for (taskName in module.tasksPlugin.taskInstances.keys) {
            graph.addVertex(GraphTaskNode.newTaskDescriptor(modulePath, taskName))
        }
    }

    @Synchronized
    open fun fillEdges(path: String?, module: Module) {
        val tasks: MutableMap<String, TaskInstance> = module.tasksPlugin.taskInstances

        // dependencies between tasks
        for (entry in tasks.entries) {
            val key = entry.key
            val value: TaskInstance = entry.value!!
            if (value.taskSpec != null) {
                for (depends in value.taskSpec!!.depends) {
                    graph.addEdge(
                        GraphTaskNode.newTaskDescriptor(path, key),
                        GraphTaskNode.newTaskVertexdepends(path, depends)
                    )
                }
            }
        }
    }

    open fun getSubGraphForTask(td: GraphTaskNode?): AbstractGraph<GraphTaskNode, GraphTaskEdge> {
        if (td == null) {
            return graph
        }

        return getSubGraphForTasks(listOf(td))
    }

    internal fun getSubGraphForTasks(roots: Collection<GraphTaskNode>): AbstractGraph<GraphTaskNode, GraphTaskEdge> {
        val graphTaskNodes = HashSet<GraphTaskNode>()
        for (root in roots) {
            if (graphTaskNodes.add(root)) getTargets(root, graphTaskNodes)
        }
        val subgraph = AsSubgraph<GraphTaskNode, GraphTaskEdge>(graph, graphTaskNodes)
        checkCycles(subgraph)
        return subgraph
    }

    open fun getTargets(td: GraphTaskNode?, set: MutableSet<GraphTaskNode>) {
        val allEdges = graph.edgesOf(td)
        for (edge in allEdges) {
            // filter only dependent tasks, not dependency
            if (edge.taskDescriptorSource == td) {
                val target = edge.taskDescriptorTarget
                if (set.add(target!!)) getTargets(target, set)
            }
        }
    }

    @Synchronized
    open fun fillModules(allModules: MutableMap<String, Module>) {
        for (entry in allModules.entries) {
            val path = entry.key
            val module: Module = entry.value!!

            fillVertexes(path, module)
        }
        for (entry in allModules.entries) {
            val path = entry.key
            val module: Module = entry.value!!

            fillEdges(path, module)
        }
        checkCycles()
    }

    open fun checkCycles() {
        checkCycles(graph)
    }

    @Synchronized
    open fun checkCycles(graph: Graph<GraphTaskNode, GraphTaskEdge>) {
        val cycleDetector = CycleDetector<GraphTaskNode, GraphTaskEdge>(graph)
        if (cycleDetector.detectCycles()) {
            val builder = StringBuilder()
            builder.append("Cycles detected!\n")

            val cycles = cycleDetector.findCycles()
            while (!cycles.isEmpty()) {
                val iterator = cycles.iterator()

                val subCycle: MutableSet<GraphTaskNode> = cycleDetector.findCyclesContainingVertex(iterator.next())
                for (sub in subCycle) {
                    builder.append(" -> '").append(sub.taskName).append("'")
                    cycles.remove(sub)
                }
            }
            throw YABuildException(builder.toString())
        }
    }

    open val buildOrderAll: MutableList<GraphTaskNode>?
        get() {
            if (tasksOrder != null) {
                return tasksOrder
            } else {
                generateBuildOrderAll()
            }

            return tasksOrder
        }

    open fun generateBuildOrderAll() {
        tasksOrder = generateBuildOrder(graph)
    }

    internal fun printDependencyTree(root: GraphTaskNode, out: PrintWriter) {
        val dependencies = getSubGraphForTask(root)
        val expanded = mutableSetOf<GraphTaskNode>()

        fun printChildren(node: GraphTaskNode, prefix: String) {
            val children = dependencies.outgoingEdgesOf(node)
                .map(dependencies::getEdgeTarget)
                .sortedBy { it.fullPath }
            children.forEachIndexed { index, child ->
                val last = index == children.lastIndex
                val branch = if (last) "└── " else "├── "
                val marker = if (dependencies.inDegreeOf(child) > 1) " [shared]" else ""
                out.println("$prefix$branch${child.fullPath}$marker")
                if (expanded.add(child)) {
                    val indent = if (last) "    " else "│   "
                    printChildren(child, prefix + indent)
                }
            }
        }

        out.println(root.fullPath)
        printChildren(root, "")
        out.flush()
    }

    open fun exportDotFile(outFile: File?) {
        val dotExporter = DOTExporter<GraphTaskNode, GraphTaskEdge>(TaskVertexNameFunction())
        dotExporter.exportGraph(graph, outFile)
    }

    @Throws(YABuildException::class)
    open fun exportImage(imgFile: File) {
        val graphAdapter = JGraphXAdapter<GraphTaskNode, GraphTaskEdge>(graph)

        for (entry in graphAdapter.getVertexToCellMap().entries) {
            val edge: GraphTaskNode = entry.key!!
            val cell = entry.value
            cell.setValue(edge.fullPath)
        }

        graphAdapter.getEdgeToCellMap().forEach { (edge: GraphTaskEdge?, cell: mxICell?) -> cell!!.setValue(null) }

        val layout: mxIGraphLayout = mxHierarchicalLayout(graphAdapter)
        layout.execute(graphAdapter.getDefaultParent())

        val image = mxCellRenderer.createBufferedImage(graphAdapter, null, 2.0, Color.WHITE, true, null)
        try {
            ImageIO.write(image, "PNG", imgFile)
        } catch (e: IOException) {
            throw YABuildException(e)
        }
    }

    @Throws(YABuildException::class)
    open fun exportGraphML(file: File) {
        val graphML = GraphMLExporter<GraphTaskNode, GraphTaskEdge>()

        graphML.setVertexAttributeProvider(object : Function<GraphTaskNode, MutableMap<String, Attribute>> {
            override fun apply(graphMember: GraphTaskNode): MutableMap<String, Attribute> {
                val toReturn: MutableMap<String, Attribute> = HashMap()
                toReturn.put("label", DefaultAttribute.createAttribute(graphMember.fullPath))
                return toReturn
            }

            override fun <V> compose(before: Function<in V, out GraphTaskNode>): Function<V, MutableMap<String, Attribute>> {
                return super.compose<V>(before)
            }

            override fun <V> andThen(after: Function<in MutableMap<String, Attribute>, out V>): Function<GraphTaskNode, V> {
                return super.andThen<V>(after)
            }
        })

        graphML.setExportEdgeLabels(true)
        graphML.setExportVertexLabels(true)
        graphML.registerAttribute("label", GraphMLExporter.AttributeCategory.NODE, AttributeType.STRING)

        try {
            BufferedWriter(FileWriter(file)).use { fileWriter ->
                graphML.exportGraph(graph, fileWriter)
            }
        } catch (e: IOException) {
            throw YABuildException(e)
        }
    }

    companion object {
        private val log: Logger? = LoggerFactory.getLogger(TasksGraph::class.java)

        @JvmStatic
        fun generateBuildOrder(graph: Graph<GraphTaskNode, GraphTaskEdge>): ArrayList<GraphTaskNode> {
            // TODO strategy
            val iterator = TopologicalOrderIterator<GraphTaskNode, GraphTaskEdge>(graph)
            val tasks = ArrayList<GraphTaskNode>()
            while (iterator.hasNext()) {
                tasks.add(iterator.next())
            }
            Collections.reverse(tasks)
            return tasks
        }

        // "exporters"
        @JvmOverloads
        @JvmStatic
        fun printBuildOrder(tasksOrder: MutableList<GraphTaskNode>, out: PrintStream = System.out) {
            out.println("Execution order:")
            for (task in tasksOrder) {
                out.println(" -> " + task.fullPath)
            }
        }
    }
}
