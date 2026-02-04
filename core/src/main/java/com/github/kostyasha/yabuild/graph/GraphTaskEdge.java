package com.github.kostyasha.yabuild.graph;

import org.jgrapht.graph.DefaultEdge;

public class GraphTaskEdge extends DefaultEdge {
    public GraphTaskEdge() {
    }

    public GraphTaskNode getTaskDescriptorSource() {
        return (GraphTaskNode) getSource();
    }

    public GraphTaskNode getTaskDescriptorTarget() {
        return (GraphTaskNode) getTarget();
    }

}
