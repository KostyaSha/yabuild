package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

public class IntegerToStringTransform implements FieldTransform<String>{
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof Integer && to == String.class;
    }

    @Override
    public String transform(AbstractTask task, Object obj) throws YABuildException {
        return ((Integer) obj).toString();
    }
}
