package com.github.kostyasha.yabuild.api.io.field.change;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.Extension;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.util.function.Consumer;

/**
 * Custom field class itself can implement this interface to handle change status.
 */
@Extension
public interface FieldChange {
    /**
     * Compare field to old field value.
     * IncrementalProvider may set here old value.
     * @param newValue this runs value
     * @param oldValue value of the previous run, null if didn't exist.
     * @param fieldName Field name for pretty logging.
     * @return ChangeStatus of the fied, null if it can't determine status.
     */
    ChangeStatus processChange(Object newValue,
                               Object oldValue,
                               String fieldName) throws YABuildException;

    /** Optionally report details from the same comparison that decides the status. */
    default ChangeStatus processChange(Object newValue, Object oldValue, String fieldName, Consumer<String> explain) {
        return processChange(newValue, oldValue, fieldName);
    }
}
