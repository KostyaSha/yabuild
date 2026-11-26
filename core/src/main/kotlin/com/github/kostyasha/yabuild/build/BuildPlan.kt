package com.github.kostyasha.yabuild.build

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.TaskResult
import com.github.kostyasha.yabuild.graph.GraphTaskEdge
import com.github.kostyasha.yabuild.graph.GraphTaskNode
import java.util.HashMap
import java.util.function.Consumer
import org.jgrapht.Graph

open class BuildPlan(
    subGraphForTask: Graph<GraphTaskNode, GraphTaskEdge>,
    buildTasks: MutableList<AbstractTask>
) {
    open val buildOrder: MutableList<AbstractTask> = java.util.List.copyOf(buildTasks)
    private val graph: Graph<GraphTaskNode, GraphTaskEdge>
    private val tasksByPath: MutableMap<String, AbstractTask> = HashMap()

    open var isStarted: Boolean = false
    var startTime: Long = 0

    open var isEnded: Boolean = false
    var endTime: Long? = null

    open var result: TaskResult? = null
    private var elapsedMillis: Long = 0
    open val totalTime: Long? get() = elapsedMillis

    init {
        this.graph = subGraphForTask
        buildTasks.forEach(Consumer { task: AbstractTask? -> tasksByPath.put(task!!.getFullPath(), task) })
    }

    open fun getPrerequisites(task: AbstractTask): MutableList<AbstractTask> {
        val node = GraphTaskNode(task.getModule().getPath(), task.taskName)
        return graph.outgoingEdgesOf(node).stream()
            .map<AbstractTask> { edge: GraphTaskEdge? -> tasksByPath.getValue(graph.getEdgeTarget(edge).fullPath) }
            .toList()
    }

    open fun start() {
        this.isStarted = true
        startTime = System.currentTimeMillis()
    }

    open fun end() {
        this.isEnded = true
        endTime = System.currentTimeMillis()
        elapsedMillis = endTime!! - startTime
    }

    open val lastTask: AbstractTask
        get() {
            val size = buildOrder.size
            return buildOrder.get(size - 1)
        }
}
