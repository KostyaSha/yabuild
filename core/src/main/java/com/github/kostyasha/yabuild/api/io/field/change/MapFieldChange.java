package com.github.kostyasha.yabuild.api.io.field.change;

import java.util.Map;

public class MapFieldChange implements EqualsFieldChange {
    @Override
    public boolean isAllowedType(Object newValue) {
        return newValue instanceof Map;
    }
}
