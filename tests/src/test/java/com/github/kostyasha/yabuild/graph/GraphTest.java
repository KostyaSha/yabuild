package com.github.kostyasha.yabuild.graph;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.File;

public class GraphTest {
    @Test
    public void testGraph() throws YABuildException {
        final Project project = new Project(new File("src/test/resources/projects/multiproject"));

        project.loadProject();

        final TasksGraph graph = project.getMGraph();
        TasksGraph.printBuildOrder(graph.getBuildOrderAll());

        final File file = new File("graph.dot");
        graph.exportDotFile(file);
    }


    @Test
    public void testCircularGraph() throws YABuildException {
        File file = new File("src/test/resources/projects/circular");

        final Project project = new Project(file);
        Assertions.assertThrows(YABuildException.class, () -> {
            project.loadProject();
        });
    }

}