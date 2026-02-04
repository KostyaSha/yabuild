package com.github.kostyasha.yabuild.api.io.field.change;

import java.util.List;

public class ListFieldChange implements EqualsFieldChange {
    @Override
    public boolean isAllowedType(Object newValue) {
        return newValue instanceof List;
    }
}
