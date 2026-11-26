package com.github.kostyasha.yabuild.graph;

import com.mxgraph.layout.hierarchical.mxHierarchicalLayout;
import com.mxgraph.layout.mxIGraphLayout;
import com.mxgraph.model.mxICell;
import com.mxgraph.util.mxCellRenderer;
import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.jgrapht.Graph;
import org.jgrapht.alg.cycle.CycleDetector;
import org.jgrapht.ext.JGraphXAdapter;
import org.jgrapht.graph.AbstractGraph;
import org.jgrapht.graph.AsSubgraph;
import org.jgrapht.graph.SimpleDirectedGraph;
import org.jgrapht.nio.Attribute;
import org.jgrapht.nio.AttributeType;
import org.jgrapht.nio.DefaultAttribute;
import org.jgrapht.nio.dot.DOTExporter;
import org.jgrapht.nio.graphml.GraphMLExporter;
import org.jgrapht.traverse.TopologicalOrderIterator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static com.github.kostyasha.yabuild.graph.GraphTaskNode.newTaskDescriptor;
import static com.github.kostyasha.yabuild.graph.GraphTaskNode.newTaskVertexdepends;

public class TasksGraph {
    private static final Logger log = LoggerFactory.getLogger(TasksGraph.class);

    private final SimpleDirectedGraph<GraphTaskNode, GraphTaskEdge> graph = new SimpleDirectedGraph<>(GraphTaskEdge.class);
    private ArrayList<GraphTaskNode> tasksOrder;

    public TasksGraph() {
    }

    public SimpleDirectedGraph<GraphTaskNode, GraphTaskEdge> getGraph() {
        return graph;
    }

    public synchronized void fillVertexes(String modulePath, Module module) {
        // define tasks itself
        for (String taskName : module.getTasksPlugin().getTaskInstances().keySet()) {
            graph.addVertex(newTaskDescriptor(modulePath, taskName));
        }
    }

    public synchronized void fillEdges(String path, Module module) {
        final Map<String, TaskInstance> tasks = module.getTasksPlugin().getTaskInstances();

        // dependencies between tasks
        for (Map.Entry<String, TaskInstance> entry : tasks.entrySet()) {
            final String key = entry.getKey();
            final TaskInstance value = entry.getValue();
            if (value.getTaskSpec() != null) {
                for (String depends : value.getTaskSpec().getDepends()) {
                    graph.addEdge(newTaskDescriptor(path, key), newTaskVertexdepends(path, depends));
                }
            }
        }
    }

    public AbstractGraph<GraphTaskNode, GraphTaskEdge> getSubGraphForTask(GraphTaskNode td) {
        if (td == null) {
            return graph;
        }

        final Set<GraphTaskNode> graphTaskNodes = new HashSet<>();
        graphTaskNodes.add(td);
        getTargets(td, graphTaskNodes);

        final AsSubgraph<GraphTaskNode, GraphTaskEdge> subgraph = new AsSubgraph<>(graph, graphTaskNodes);
        checkCycles(subgraph);
        return subgraph;
    }

    public void getTargets(GraphTaskNode td, Set<GraphTaskNode> set) {
        final Set<GraphTaskEdge> allEdges = graph.edgesOf(td);
        for (GraphTaskEdge edge : allEdges) {
            // filter only dependent tasks, not dependency
            if (edge.getTaskDescriptorSource().equals(td)) {
                final GraphTaskNode target = edge.getTaskDescriptorTarget();
                set.add(target);
                getTargets(target, set);
            }
        }
    }

    public synchronized void fillModules(Map<String, Module> allModules) {
        for (Map.Entry<String, Module> entry : allModules.entrySet()) {
            final String path = entry.getKey();
            final Module module = entry.getValue();

            fillVertexes(path, module);
        }
        for (Map.Entry<String, Module> entry : allModules.entrySet()) {
            final String path = entry.getKey();
            final Module module = entry.getValue();

            fillEdges(path, module);
        }
        checkCycles();
    }

    public void checkCycles() {
        checkCycles(graph);
    }

    public synchronized void checkCycles(Graph<GraphTaskNode, GraphTaskEdge> graph) {
        final CycleDetector<GraphTaskNode, GraphTaskEdge> cycleDetector = new CycleDetector<>(graph);
        if (cycleDetector.detectCycles()) {
            StringBuilder builder = new StringBuilder();
            builder.append("Cycles detected!\n");

            final Set<GraphTaskNode> cycles = cycleDetector.findCycles();
            while (!cycles.isEmpty()) {
                final Iterator<GraphTaskNode> iterator = cycles.iterator();

                Set<GraphTaskNode> subCycle = cycleDetector.findCyclesContainingVertex(iterator.next());
                for (GraphTaskNode sub : subCycle) {
                    builder.append(" -> '").append(sub.getTaskName()).append("'");
                    cycles.remove(sub);
                }
            }
            throw new YABuildException(builder.toString());
        }
    }

    public List<GraphTaskNode> getBuildOrderAll() {
        if (tasksOrder != null) {
            return tasksOrder;
        } else {
            generateBuildOrderAll();
        }

        return tasksOrder;
    }

    public static ArrayList<GraphTaskNode> generateBuildOrder(Graph<GraphTaskNode, GraphTaskEdge> graph) {
        // TODO strategy
        final TopologicalOrderIterator<GraphTaskNode, GraphTaskEdge> iterator = new TopologicalOrderIterator<>(graph);
        final ArrayList<GraphTaskNode> tasks = new ArrayList<>();
        while (iterator.hasNext()) {
            tasks.add(iterator.next());
        }
        Collections.reverse(tasks);
        return tasks;
    }

    public void generateBuildOrderAll() {
        tasksOrder = generateBuildOrder(graph);
    }

    // "exporters"
    public static void printBuildOrder(List<GraphTaskNode> tasksOrder) {
        printBuildOrder(tasksOrder, System.out);
    }

    public static void printBuildOrder(List<GraphTaskNode> tasksOrder, java.io.PrintStream out) {
        out.println("Execution order:");
        for (GraphTaskNode task : tasksOrder) {
            out.println(" -> " + task.getFullPath());
        }
    }

    public void exportDotFile(File outFile) {
        final DOTExporter<GraphTaskNode, GraphTaskEdge> dotExporter = new DOTExporter<>(new TaskVertexNameFunction());
        dotExporter.exportGraph(graph, outFile);
    }


    public void exportImage(File imgFile) throws YABuildException {
        JGraphXAdapter<GraphTaskNode, GraphTaskEdge> graphAdapter = new JGraphXAdapter<>(graph);

        for (Map.Entry<GraphTaskNode, mxICell> entry : graphAdapter.getVertexToCellMap().entrySet()) {
            GraphTaskNode edge = entry.getKey();
            mxICell cell = entry.getValue();
            cell.setValue(edge.getFullPath());
        }

        graphAdapter.getEdgeToCellMap().forEach((edge, cell) -> cell.setValue(null));

        mxIGraphLayout layout = new mxHierarchicalLayout(graphAdapter);
        layout.execute(graphAdapter.getDefaultParent());

        BufferedImage image = mxCellRenderer.createBufferedImage(graphAdapter, null, 2, Color.WHITE, true, null);
        try {
            ImageIO.write(image, "PNG", imgFile);
        } catch (IOException e) {
            throw new YABuildException(e);
        }
    }

    public void exportGraphML(File file) throws YABuildException {
        GraphMLExporter<GraphTaskNode, GraphTaskEdge> graphML = new GraphMLExporter<>();

        graphML.setVertexAttributeProvider(new Function<>() {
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

        graphML.setExportEdgeLabels(true);
        graphML.setExportVertexLabels(true);
        graphML.registerAttribute("label", GraphMLExporter.AttributeCategory.NODE, AttributeType.STRING);

        try (BufferedWriter fileWriter = new BufferedWriter(new FileWriter(file))) {
            graphML.exportGraph(graph, fileWriter);
        } catch (IOException e) {
            throw new YABuildException(e);
        }
    }

}
