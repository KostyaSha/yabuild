package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.StringProvider;

public class StringToStringProviderTransform implements FieldTransform<StringProvider> {
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof String && to == StringProvider.class;
    }

    @Override
    public StringProvider transform(AbstractTask task, Object obj) {
        return StringProvider.newStringProvider((String) obj);
    }
}
