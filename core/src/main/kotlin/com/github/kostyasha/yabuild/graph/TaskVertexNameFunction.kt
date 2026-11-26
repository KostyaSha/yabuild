package com.github.kostyasha.yabuild.graph

import java.util.function.Function

open class TaskVertexNameFunction : Function<GraphTaskNode, String> {
    override fun apply(t: GraphTaskNode): String {
        return "\"" + t.fullPath + "\""
    }
}
