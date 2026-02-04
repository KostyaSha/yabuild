package com.github.kostyasha.yabuild.api.io.field;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

public interface FieldsInitializer {

    void initializeFields(AbstractTask task) throws YABuildException;
}
