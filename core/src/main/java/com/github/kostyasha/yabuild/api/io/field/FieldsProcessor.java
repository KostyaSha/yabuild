package com.github.kostyasha.yabuild.api.io.field;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.lang.reflect.Field;

public interface FieldsProcessor {

    /**
     * Find whether field was changed or not.
     */
    ChangeStatus processField(Field field, boolean optional, boolean ignoreChangeStatus, AbstractTask task) throws YABuildException;

    ChangeStatus processFields(AbstractTask task) throws YABuildException;

}
