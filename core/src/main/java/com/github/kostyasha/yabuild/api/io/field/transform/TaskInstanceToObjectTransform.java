package com.github.kostyasha.yabuild.api.io.field.transform;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.TaskInstance;

public class TaskInstanceToObjectTransform implements FieldTransform<Object> {
    @Override
    public boolean canTransform(Object from, Class<?> to) {
        return from instanceof TaskInstance && Object.class.isAssignableFrom(to);
    }

    @Override
    public Object transform(AbstractTask task, Object taskInstance) {
        return ((TaskInstance) taskInstance).getTask().getOutput();
    }
}
