package com.github.kostyasha.yabuild.api.io.field.change;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.io.DirectoryProvider;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

public class DirectoryProviderFieldChange implements FieldChange {
//    @Override
//    public boolean isAcceptable(Object target) {
//        return target instanceof DirectoryProvider;
//    }

    @Override
    public ChangeStatus processChange(Object newValue, Object oldValue, String fieldName) throws YABuildException {
        if (!(newValue instanceof DirectoryProvider directoryProvider)) {
            return null;
        }

        if (oldValue == null) {
            return ChangeStatus.NEW;
        } else if (oldValue instanceof DirectoryProvider olddp) {
            if (directoryProvider.isChanged(olddp)) {
                return ChangeStatus.CHANGED;
            } else {
                return ChangeStatus.UPTODATE;
            }
        }
        throw new IllegalStateException("Unmatched class: " + newValue + " for : '" + fieldName + "'");
    }
}
