package com.github.kostyasha.yabuild.api.io.field;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.InputProvider;
import com.github.kostyasha.yabuild.api.io.field.transform.FieldTransform;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Initializes and transforms to other types Task's fields.
 * input - objects specified by user in DSL
 * inputResulted - transformed inputs that must match Task's field type.
 */
public class SequentialFieldsInitializer implements FieldsInitializer {
    private static final Logger log = LoggerFactory.getLogger(SequentialFieldsInitializer.class);

    private final List<Class<?>> inputClasses;
    private final List<Class<?>> inputResultedClasses;
    private final List<FieldTransform<?>> transformers;

    public SequentialFieldsInitializer(List<Class<?>> inputClasses,
                                       List<Class<?>> inputResultedClasses,
                                       List<FieldTransform<?>> transformers) {
        this.inputClasses = inputClasses;
        this.inputResultedClasses = inputResultedClasses;
        this.transformers = transformers;
    }

    @Override
    public void initializeFields(AbstractTask task) throws YABuildException {
        try {
            initializeTaskFields(task);
        } catch (IllegalAccessException e) {
            throw new YABuildException(e);
        }
    }

    private void initializeTaskFields(AbstractTask task) throws IllegalAccessException, YABuildException {
        final Map<String, Object> otherProperties = task.getOtherProperties();
        // bind Input parameters from DSL definition
        if (otherProperties == null || otherProperties.isEmpty()) {
            return;
        }

        Set<Field> taskFields = new HashSet<>();
//        taskFields.addAll(asList(task.getClass().getDeclaredFields()));
//        taskFields.addAll(asList(task.getClass().getFields()));

        taskFields.addAll(FieldUtils.getFieldsListWithAnnotation(task.getClass(), Input.class));

        for (Map.Entry<String, Object> property : otherProperties.entrySet()) {
            final String fieldName = property.getKey();
            Object fieldValue = property.getValue();
            if (fieldValue == null) {
                throw new YABuildException(String.format("Field '%s' has null value", fieldName));
            }

            // search annotated fields for this property
            boolean foundField = false;

            for (final Field field : taskFields) {
                if (!fieldName.equals(field.getName())) {
                    continue;
                }

                if (!field.isAnnotationPresent(Input.class)) {
                    // process only all Inputs
                    continue;
                }

                final Class<?> fieldClass = field.getType();

                // in fact everything that FieldChange can verify are allowed.
//                checkAllowedResultedInput(field);

                if (fieldValue != null) {
                    if (fieldValue instanceof InputProvider<?> ip) {
                        ip.onTaskInitialize();
                    }

                    fieldValue = tryTransform(task, fieldValue, fieldClass, fieldName);

//                    checkAllowedInputClass(fieldValue);

//                if (value instanceof Iterable<?> it) {
//                    for (Object o : it) {
//                        checkAllowedInputClass(o);
//                    }
//                } else {
//                    checkAllowedInputClass(value);
//                }

                    FieldUtils.writeField(task, fieldName, fieldValue, true);
                    foundField = true;
                } else if (field.isAnnotationPresent(Input.class)) {
                    final Input input = field.getAnnotation(Input.class);
                    // don't care whether it null or not
                    if (!input.required()) {
                        foundField = true;
                    }
                }
                break;
            }

            if (!foundField) {
                throw new IllegalStateException("Unknown field: '" + fieldName +
                                                "' for task: '" + task.getTaskName() + "'");
            }
        }
    }

    private Object tryTransform(AbstractTask task,
                                         Object value,
                                         Class<?> targetClass,
                                         String fieldName) throws YABuildException {
        // transform single object
        boolean tryTransform = true;
        while (tryTransform) {
            tryTransform = false;

            for (FieldTransform<?> transformer : transformers) {
                try {
                    if (transformer.canTransform(value, targetClass)) {
                        Object newValue = transformer.transform(task, value);
                        if (newValue == null) {
                            log.error("Field '{}' transformed '{}' -> '{}'.", fieldName, value.getClass().getName(),
                                    newValue);
                            break;
                        } else {
                            log.debug("Field '{}' transformed '{}' -> '{}'.", fieldName, value.getClass().getName(),
                                    newValue.getClass().getName());
                        }
                        value = newValue;
                        // i.e. TaskInstance is converted to Object from @Output,
                        // then it may be converted to required field.
                        if (value.getClass() != targetClass) {
                            tryTransform = true;
                        }
                        break;
                    }
                } catch (Throwable t) {
                    log.error("Transform query failed for '" + fieldName + "'.");
                    throw t;
                }
            }
        }

        if (!targetClass.isAssignableFrom(value.getClass())) {
            throw new YABuildException("Can't transform field '" + fieldName +
                                      "' from class '" + value.getClass().getName() +
                                      "' to class '" + targetClass.getName() + "'");
        }
        return value;
    }

    private void checkAllowedInputClass(Object value) {
        boolean allowedClass = false;
        for (Class<?> cl : inputClasses) {
            if (cl.isAssignableFrom(value.getClass())) {
                allowedClass = true;
                break;
            }
        }
        if (!allowedClass) {
            throw new IllegalStateException("Unknown field type " + value.getClass());
        }
    }

    private void checkAllowedResultedInput(Field field) {
        final Class<?> outputClass = field.getType();
        boolean allowedClass = false;
        for (Class<?> cl : inputResultedClasses) {
            if (cl.isAssignableFrom(outputClass)) {
                allowedClass = true;
                break;
            }
        }
        if (!allowedClass) {
            throw new IllegalStateException("Unknown field type '" + outputClass.getName() + "'");
        }
    }

}
