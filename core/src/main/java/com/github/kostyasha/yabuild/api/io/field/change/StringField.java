package com.github.kostyasha.yabuild.api.io.field.change;

/**
 * TODO replace with StringProvider
 */
public class StringField implements EqualsFieldChange {
    @Override
    public boolean isAllowedType(Object newValue) {
        return newValue instanceof String;
    }
}
