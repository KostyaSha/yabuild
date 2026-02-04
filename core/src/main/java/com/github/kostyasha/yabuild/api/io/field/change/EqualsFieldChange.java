package com.github.kostyasha.yabuild.api.io.field.change;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

public interface EqualsFieldChange extends FieldChange {
//    @Override
//    public boolean isAcceptable(Object target) {
//        return (target instanceof EqualsInputProvider<?> ||
//                target.getClass().getAnnotation(com.github.kostyasha.yabuild.api.io.field.change.annotation.EqualsFieldChange.class) != null);
//    }

    boolean isAllowedType(Object newValue);
//    default boolean isAllowedType(Object newValue) {
//        if (!(newValue instanceof EqualsInputProvider<?> ||
//              newValue.getClass().getAnnotation(com.github.kostyasha.yabuild.api.io.field.change.annotation.EqualsFieldChange.class) != null)) {
//            return false;
//        }
//        return true;
//    }

    @Override
    default ChangeStatus processChange(Object newValue,
                                      Object oldValue,
                                      String fieldName) throws YABuildException {
        if (!isAllowedType(newValue)) {
            return null;
        }

        if (oldValue == null) {
            return ChangeStatus.NEW;
        }

        // old and new a allowed to be compared with .equals()
        if (!oldValue.equals(newValue)) {
            return ChangeStatus.CHANGED;
        }
        return ChangeStatus.UPTODATE;
    }
}
