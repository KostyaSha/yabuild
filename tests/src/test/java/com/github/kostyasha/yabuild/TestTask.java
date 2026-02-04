package com.github.kostyasha.yabuild;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

@Task
public class TestTask extends AbstractTask {
    @Override
    public void doBuild() throws YABuildException {
    // do nothing
    }
}
