package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.Extension;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.exceptions.YABuildException;


/**
 * Allows transform task inputs into task expected type objects.
 */
@Extension
public interface FieldTransform<T> {

    boolean canTransform(Object from, Class<?> to);

    T transform(AbstractTask task, Object from) throws YABuildException;
}
