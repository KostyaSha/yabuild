package com.github.kostyasha.yabuild.api.io.field.change;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.io.StringProvider;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

public class StringProviderFieldChange implements FieldChange {
//    @Override
//    public boolean isAcceptable(Object target) {
//        return target instanceof StringProvider;
//    }

    @Override
    public ChangeStatus processChange(Object newValue, Object oldValue, String fieldName) throws YABuildException {
        if (!(newValue instanceof StringProvider strp)) {
            return null;
        }
        strp.setOldValue(oldValue);
        return strp.compareToOld(oldValue);
    }
}
