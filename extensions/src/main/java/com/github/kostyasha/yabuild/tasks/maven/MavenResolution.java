package com.github.kostyasha.yabuild.tasks.maven;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.io.field.change.FieldChange;

public enum MavenResolution implements FieldChange {
    DIRECT,
    TRANSITIVE,
    LOCKED;

    @Override
    public ChangeStatus processChange(Object newValue, Object oldValue, String fieldName) {
        if (oldValue == null) return ChangeStatus.NEW;
        return newValue == oldValue ? ChangeStatus.UPTODATE : ChangeStatus.CHANGED;
    }
}
