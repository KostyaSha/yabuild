package com.github.kostyasha.yabuild.api.io.field.change;

/**
 * We can't mark Boolean with @EqualsFieldChange.
 * TODO replace with BooleanProvider.
 */
public class BooleanFieldChange implements EqualsFieldChange {
    @Override
    public boolean isAllowedType(Object newValue) {
        return newValue instanceof Boolean;
    }
}
