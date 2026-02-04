package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.StringsProvider;

public class StringToStringsProviderTransform implements FieldTransform<StringsProvider> {
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof String && to == StringsProvider.class;
    }

    @Override
    public StringsProvider transform(AbstractTask task, Object obj) {
        return StringsProvider.newStringsProvider((String) obj);
    }
}
