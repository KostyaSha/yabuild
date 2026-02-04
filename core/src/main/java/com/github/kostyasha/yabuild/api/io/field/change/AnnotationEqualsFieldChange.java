package com.github.kostyasha.yabuild.api.io.field.change;

public class AnnotationEqualsFieldChange implements EqualsFieldChange {

    @Override
    public boolean isAllowedType(Object newValue) {
        return newValue.getClass()
                       .getAnnotation(com.github.kostyasha.yabuild.api.io.field.change.annotation.EqualsFieldChange.class) != null;
    }
}
