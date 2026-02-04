package com.github.kostyasha.yabuild.tasks.maven;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.io.field.change.FieldChange;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

public class MavenRepoFieldChange implements FieldChange {
    @Override
    public ChangeStatus processChange(Object newValue,
                                      Object oldValue,
                                      String fieldName) throws YABuildException {
        if (newValue instanceof MavenRepo mavenRepo) {
            if (oldValue == null) {
                return ChangeStatus.NEW;
            } else if (mavenRepo.equals(oldValue)) {
                return ChangeStatus.CHANGED;
            } else {
                return ChangeStatus.UPTODATE;
            }
        }

        return null;
    }
}
