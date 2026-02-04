package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.graph.GraphTaskEdge;
import com.github.kostyasha.yabuild.graph.GraphTaskNode;
import com.github.kostyasha.yabuild.graph.TasksGraph;
import org.jgrapht.graph.SimpleDirectedGraph;
import org.jgrapht.nio.Attribute;
import org.jgrapht.nio.DefaultAttribute;
import org.jgrapht.nio.dot.DOTExporter;

import java.io.PrintWriter;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

@Task
public class PrintAllTasksTask extends AbstractTask {

    @Override
    public boolean isAlwaysRun() {
        return true;
    }

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        final Project project = getModule().getProject();
        final TasksGraph mGraph = project.getMGraph();

        final SimpleDirectedGraph<GraphTaskNode, GraphTaskEdge> graph = mGraph.getGraph();

        final DOTExporter<GraphTaskNode, GraphTaskEdge> dotExporter = new DOTExporter<>();
        dotExporter.setVertexAttributeProvider(new Function<>() {
            @Override
            public Map<String, Attribute> apply(GraphTaskNode graphMember) {
                Map<String, Attribute> toReturn = new HashMap<>();
                toReturn.put("label", DefaultAttribute.createAttribute(graphMember.getFullPath()));
                return toReturn;
            }

            @Override
            public <V> Function<V, Map<String, Attribute>> compose(Function<? super V, ? extends GraphTaskNode> before) {
                return Function.super.compose(before);
            }

            @Override
            public <V> Function<GraphTaskNode, V> andThen(Function<? super Map<String, Attribute>, ? extends V> after) {
                return Function.super.andThen(after);
            }
        });

        dotExporter.exportGraph(graph, new PrintWriter(getPrintStream(), true));
    }
}
