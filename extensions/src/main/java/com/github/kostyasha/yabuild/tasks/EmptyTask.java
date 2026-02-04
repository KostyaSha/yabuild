package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

/**
 * For example for chaining tasks with depends.
 */
@Task
public class EmptyTask extends AbstractTask {
    @Override
    public boolean isAlwaysRun() {
        return true;
    }

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        // do nothing
    }
}
