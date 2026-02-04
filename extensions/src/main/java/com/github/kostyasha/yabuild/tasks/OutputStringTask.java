package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.StringProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

@Task
public class OutputStringTask extends AbstractTask {
    @Output
    StringProvider out;

    @Override
    public boolean isAlwaysRun() {
        return true;
    }

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        out = StringProvider.newStringProvider("out string");
        logln("Returning output string '", out.get(), "'");
    }
}
