package com.github.kostyasha.yabuild.exceptions;

public class TaskFailure extends YABuildException {
    public TaskFailure(Throwable t) {
        super(t);
    }
}
