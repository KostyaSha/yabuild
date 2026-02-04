package com.github.kostyasha.yabuild.graph;

import java.util.function.Function;

public class TaskVertexNameFunction implements Function<GraphTaskNode, String> {
    @Override
    public String apply(GraphTaskNode t) {
        return "\"" + t.getFullPath() + "\"";
    }
}
