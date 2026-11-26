package com.github.kostyasha.yabuild.api.io.field;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.util.List;

public interface FieldsInitializer {

    /** One configured field that can be bound once its own producers have finished. */
    record InputPreparation(String fieldName, List<TaskInstance> producers, Runnable bind) {}

    /** Other fields are initialized by the executor after all task dependencies finish. */
    default List<InputPreparation> planEarlyInputs(AbstractTask task) {
        return List.of();
    }

    void initializeFields(AbstractTask task) throws YABuildException;
}
