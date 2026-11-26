package com.github.kostyasha.yabuild.graph

import org.jgrapht.graph.DefaultEdge

open class GraphTaskEdge() : DefaultEdge() {
    open val taskDescriptorSource: GraphTaskNode?
        get() = getSource() as GraphTaskNode?

    open val taskDescriptorTarget: GraphTaskNode?
        get() = getTarget() as GraphTaskNode?
}
