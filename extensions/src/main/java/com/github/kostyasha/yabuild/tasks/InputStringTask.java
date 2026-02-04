package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

@Task
public class InputStringTask extends AbstractTask {

    @Input(required = true)
    private String input;


    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        logln("Input parameter: ", input);
    }
}
