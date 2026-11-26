package com.github.kostyasha.yabuild.api

import java.io.IOException

/** Supplies named implementation fingerprints for automatic task versioning.  */
interface TaskVersionStrategy {
    /**
     * Return stable input names and deterministic fingerprints. An IOException forces a rebuild.
     * YABuild shares one strategy instance per class per project. Implementations must have a
     * public no-argument constructor.
     */
    @Throws(IOException::class)
    fun snapshot(task: AbstractTask): MutableMap<String, String>

    /** Label for a snapshot entry in build --explain.  */
    fun inputLabel(): String {
        return "Implementation input"
    }
}
