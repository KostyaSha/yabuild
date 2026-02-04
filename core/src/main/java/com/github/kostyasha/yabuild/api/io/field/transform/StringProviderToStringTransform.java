package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.StringProvider;

public class StringProviderToStringTransform implements FieldTransform<String> {
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof StringProvider && to == String.class;
    }

    @Override
    public String transform(AbstractTask task, Object stringProvider) {
        return ((StringProvider) stringProvider).get();
    }
}
