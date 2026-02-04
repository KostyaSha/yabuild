package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import groovy.lang.Closure;

/**
 * Task allows to write code as `exec` parameter in task definition.
 * i.e.
 * <pre>
 * tasks.create("myotherTask", ScriptedTask) {
 *     exec = {
 *         println("Executing my other task")
 *     }
 * }
 * </pre>
 */
@Task
public class ScriptedTask extends AbstractTask {
    @Input(required = false)
    boolean runAlways = true;

    /**
     * Closure that will be executed as task action.
     */
    @Input(required = false)
    public Closure exec;

    public Closure<?> getExec() {
        return exec;
    }

    @Output
    Object out;

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        if (exec != null) {
            // execute method in context of this Task
            // then '$taskName' will resolve
            exec.setDelegate(this);
            exec.setResolveStrategy(Closure.DELEGATE_FIRST);
            out = exec.call(this);
        }
    }
}
