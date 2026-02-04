package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

@Task
public class HelloWorldTask extends AbstractTask {
    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        logln("Hello world task!");
    }
}
