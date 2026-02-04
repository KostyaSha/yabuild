package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

/**
 * input variable: "input".
 */
@Task
public class PrintInputTask extends AbstractTask {
    @Input
    private Object input;

    @Override
    public boolean isAlwaysRun() {
        return true;
    }

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        logln("Printing input: '", input, "'");
    }
}
