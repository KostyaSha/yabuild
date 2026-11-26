package com.github.kostyasha.yabuild.tasks.java;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.io.field.change.FieldChange;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

/** Execution mode for the Java entry point compiled by JavaTask. */
public enum IsolationMode implements FieldChange {
    ISOLATION_NONE("none"),
    ISOLATION_CLASSLOADER("classloader"),
    ISOLATION_FORK("fork");

    public final String mode;

    IsolationMode(String mode) {
        this.mode = mode;
    }

    @Override
    public ChangeStatus processChange(Object newValue, Object oldValue, String fieldName) throws YABuildException {
        if (newValue instanceof IsolationMode im) {
            if (oldValue == null) {
                return ChangeStatus.NEW;
            } else if (!((IsolationMode) oldValue).mode.equals(im.mode)) {
                return ChangeStatus.CHANGED;
            }
            return ChangeStatus.UPTODATE;
        }
        return null;
    }
}
