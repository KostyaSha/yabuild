package com.github.kostyasha.yabuild.api;

import java.io.IOException;
import java.util.Map;

/** Supplies named implementation fingerprints for automatic task versioning. */
public interface TaskVersionStrategy {
    /**
     * Return stable input names and deterministic fingerprints. An IOException forces a rebuild.
     * YABuild shares one strategy instance per class per project. Implementations must have a
     * public no-argument constructor.
     */
    Map<String, String> snapshot(AbstractTask task) throws IOException;

    /** Label for a snapshot entry in build --explain. */
    default String inputLabel() {
        return "Implementation input";
    }
}
