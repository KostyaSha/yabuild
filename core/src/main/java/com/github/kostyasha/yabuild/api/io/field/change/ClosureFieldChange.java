package com.github.kostyasha.yabuild.api.io.field.change;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import groovy.lang.Closure;

public class ClosureFieldChange implements FieldChange {
    @Override
    public ChangeStatus processChange(Object newValue, Object oldValue, String fieldName) throws YABuildException {
        if (!(newValue instanceof Closure<?>)) {
            return null;
        }
        // always changed because we need process closure internals
        return ChangeStatus.ALWAYSRUN;
    }
}
