package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.StringsProvider;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.util.List;

public class ListStringToStringsProviderTransform implements FieldTransform<StringsProvider> {
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        if (to != StringsProvider.class) {
            return false;
        }

        if (from instanceof List lo) {
            for (Object o : lo)  {
                if (!(o instanceof String)) {
                    return false;
                }
            }
        } else {
            return false;
        }
        return true;
    }

    @Override
    public StringsProvider transform(AbstractTask task, Object obj) throws YABuildException {
        final List<String> strings = (List<String>) obj;
        return StringsProvider.newStringsProvider(strings);
    }
}
