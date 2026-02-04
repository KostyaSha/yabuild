package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.DirectoryBuilder;
import com.github.kostyasha.yabuild.api.io.DirectoryProvider;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

public class DirectoryBuilderToDirectoryProvider implements FieldTransform<DirectoryProvider> {
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof DirectoryBuilder && DirectoryProvider.class == to;
    }

    @Override
    public DirectoryProvider transform(AbstractTask task, Object obj) throws YABuildException {
        final DirectoryBuilder directoryBuilder = (DirectoryBuilder) obj;

        return directoryBuilder.get();
    }
}
