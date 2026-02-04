package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.StringProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import static com.github.kostyasha.yabuild.api.io.StringProvider.newStringProvider;

@Task
public class InputOutputStringTask extends AbstractTask {
    @Input
    public StringProvider input;

    @Output
    StringProvider output;

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        logln("Assigning output string from input string: '", input.get(), "'");
        output = newStringProvider(input.get());
    }
}
