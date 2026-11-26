package com.github.kostyasha.yabuild.api.io.field;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.TaskState;
import com.github.kostyasha.yabuild.api.io.field.change.FieldChange;
import com.github.kostyasha.yabuild.exceptions.FieldProcessorException;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public class SequientialFieldsProcessor implements FieldsProcessor {
    private static final Logger log = LoggerFactory.getLogger(SequientialFieldsProcessor.class);
    final Set<FieldChange> fieldChanges;

    public SequientialFieldsProcessor(Set<FieldChange> fieldChanges) {
        this.fieldChanges = fieldChanges;
//        fieldChanges = new ArrayList<>();
//        for (Class<FieldChange> fieldChangeCl : ClassUtils.findImplementingClasses(FieldChange.class)) {
//            try {
//                fieldChanges.add(fieldChangeCl.getDeclaredConstructor().newInstance());
//            } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
//                     NoSuchMethodException e) {
//                throw new RuntimeException(e);
//            }
//        }
    }

    public ChangeStatus processField(Field field,
                                     boolean optional,
                                     boolean ignoreChangeStatus,
                                     AbstractTask task) throws YABuildException {
        return processField(field, optional, ignoreChangeStatus, task, null);
    }

    private ChangeStatus processField(Field field, boolean optional, boolean ignoreChangeStatus,
                                      AbstractTask task, Consumer<String> explain) {
        final String fieldName = field.getName();
        Object fieldObject;
        try {
            fieldObject = FieldUtils.readField(field, task, true);
        } catch (IllegalAccessException e) {
            throw new FieldProcessorException(e);
        }
        final TaskState previousState = task.getPreviousState();
        Object oldValue = null;
        if (previousState != null) {
             oldValue = previousState.getInput(fieldName);
        }
        // uninitalised field
        if (fieldObject == null) {
            if (!optional) {
                throw new IllegalStateException("Field '" + fieldName + "' is null and not optional!");
            }
            if (ignoreChangeStatus) {
                return ChangeStatus.IGNORE;
            }

            if (oldValue == null) {
                return ChangeStatus.UPTODATE;
            } else {
                if (explain != null) explain.accept("value was cleared");
                return ChangeStatus.CHANGED;
            }
        }

        return getChangeStatus(fieldObject, oldValue, fieldName, explain);
    }

    private ChangeStatus getChangeStatus(Object fieldObject,
                                         Object oldValue,
                                         String fieldName, Consumer<String> explain) throws YABuildException {
        if (fieldObject instanceof FieldChange fieldChange) {
            final ChangeStatus changeStatus = fieldChange.processChange(fieldObject, oldValue, fieldName, explain);
            if (changeStatus != null) {
                return changeStatus;
            }
        }

        for (FieldChange fieldChange : fieldChanges) {
            final ChangeStatus changeStatus = fieldChange.processChange(fieldObject, oldValue, fieldName, explain);
            if (changeStatus != null) {
                return changeStatus;
            }
        }

        throw new IllegalStateException("Field '" + fieldName + "' unknown FieldChange type: '" + fieldObject.getClass().getName() + "'!");
    }

    @Override
    public ChangeStatus processFields(AbstractTask task) throws YABuildException {
        return processFields(task, null);
    }

    @Override
    public ChangeStatus processFields(AbstractTask task, List<String> reasons) throws YABuildException {
        TaskState previousState = task.getPreviousState();
        boolean report = reasons != null && previousState != null;
        final Class<? extends AbstractTask> taskClass = task.getClass();
        ChangeStatus changeStatus = ChangeStatus.NOINPUT;
        final List<Field> inputs = FieldUtils.getFieldsListWithAnnotation(taskClass, Input.class);
        for (Field field : inputs) {
            final Input annotation = field.getAnnotation(Input.class);
            boolean optional = !annotation.required();
            boolean ignoreChangeStatus = annotation.ignoreChangeStatus();
            int before = report ? reasons.size() : 0;
            String name = field.getName();
            Consumer<String> details = report && annotation.serializable() && !ignoreChangeStatus
                    ? detail -> reasons.add("Input '" + name + "': " + detail + ".")
                    : null;
            final ChangeStatus status = processField(field, optional, ignoreChangeStatus, task, details);
            if (report && reasons.size() == before && status.level < ChangeStatus.UPTODATE.level) {
                String reason = switch (status) {
                    case ALWAYSRUN -> "requires execution on every build";
                    case NEW -> "has no previous value";
                    default -> "value changed";
                };
                reasons.add("Input '" + name + "': " + reason + ".");
            }
            log.debug("Field '{}' change status: '{}'", field.getName(), status.text);
            if (status.level < changeStatus.level) {
                log.debug("Field '{}' changed task status to '{}'", field.getName(), status.text);
                changeStatus = status;
            }
        }

        ChangeStatus outputChangeStatus = ChangeStatus.NEW;
        if (previousState != null) {
            outputChangeStatus = previousState.getOutputChangeStatus(reasons == null ? null : reasons::add);
        }
        if (outputChangeStatus.level < changeStatus.level) {
            log.debug("@Output changed task status to '{}'", outputChangeStatus.text);
            changeStatus = outputChangeStatus;
        }

        return changeStatus;
    }
}
