package com.github.kostyasha.yabuild.build;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.graph.GraphTaskEdge;
import com.github.kostyasha.yabuild.graph.GraphTaskNode;
import org.jgrapht.Graph;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BuildPlan {
    private final List<AbstractTask> buildOrder;
    private final Graph<GraphTaskNode, GraphTaskEdge> graph;
    private final Map<String, AbstractTask> tasksByPath = new HashMap<>();

    boolean started = false;
    long startTime;

    boolean ended = false;
    Long endTime;

    TaskResult result = null;
    private long totalTime;

    public BuildPlan(Graph<GraphTaskNode, GraphTaskEdge> subGraphForTask, List<AbstractTask> buildTasks) {
        this.buildOrder = List.copyOf(buildTasks);
        this.graph = subGraphForTask;
        buildTasks.forEach(task -> tasksByPath.put(task.getFullPath(), task));
    }

    public List<AbstractTask> getBuildOrder() {
        return buildOrder;
    }

    public List<AbstractTask> getPrerequisites(AbstractTask task) {
        GraphTaskNode node = new GraphTaskNode(task.getModule().getPath(), task.getTaskName());
        return graph.outgoingEdgesOf(node).stream()
                .map(edge -> tasksByPath.get(graph.getEdgeTarget(edge).getFullPath()))
                .toList();
    }

    public boolean isStarted() {
        return started;
    }

    public void start() {
        this.started = true;
        startTime = System.currentTimeMillis();
    }

    public boolean isEnded() {
        return ended;
    }

    public void end() {
        this.ended = true;
        endTime = System.currentTimeMillis();
        totalTime = endTime - startTime;
    }

    public Long getTotalTime() {
        return totalTime;
    }

    public TaskResult getResult() {
        return result;
    }

    public void setResult(TaskResult result) {
        this.result = result;
    }

    public AbstractTask getLastTask() {
        final int size = buildOrder.size();
        return buildOrder.get(size - 1);
    }
}
