package com.github.kostyasha.yabuild.api.io.field;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.api.TaskInstancesDependency;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.InputProvider;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.api.io.field.transform.FieldTransform;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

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
        Map<String, Object> properties = task.getOtherProperties();
        if (properties != null) properties.forEach((name, value) -> bind(task, name, value));
    }

    @Override
    public List<InputPreparation> planEarlyInputs(AbstractTask task) {
        Map<String, Object> properties = task.getOtherProperties();
        if (properties == null) return List.of();

        List<InputPreparation> inputs = new ArrayList<>();
        properties.forEach((name, value) -> {
            List<TaskInstance> producers = new ArrayList<>();
            Field field = FieldUtils.getField(task.getClass(), name, true);
            if (field == null || !field.isAnnotationPresent(Input.class)) return;
            boolean expandsFilePaths = ProductsProvider.class.isAssignableFrom(field.getType());
            if (collectProducers(value, producers, expandsFilePaths)) {
                inputs.add(new InputPreparation(name, List.copyOf(producers), () -> bind(task, name, value)));
            }
        });
        return inputs;
    }

    private static boolean collectProducers(Object value, List<TaskInstance> producers, boolean expandsFilePaths) {
        if (value instanceof TaskInstance producer) {
            producers.add(producer);
        } else if (value instanceof TaskInstancesDependency dependency) {
            producers.addAll(dependency.getTaskInstances());
        } else if (value instanceof Collection<?> values) {
            for (Object element : values) {
                if (!collectProducers(element, producers, expandsFilePaths)) return false;
            }
        } else {
            // Opaque providers, closures and filesystem builders may rely on explicit depends().
            if (value instanceof String) return !expandsFilePaths;
            return value instanceof Number || value instanceof Boolean || value instanceof Enum<?>;
        }
        return true;
    }

    private void bind(AbstractTask task, String name, Object value) {
        if (value == null) throw new YABuildException("Field '" + name + "' has null value");
        Field field = FieldUtils.getField(task.getClass(), name, true);
        if (field == null || !field.isAnnotationPresent(Input.class)) {
            throw new IllegalStateException("Unknown field: '" + name + "' for task: '" + task.getTaskName() + "'");
        }
        if (value instanceof InputProvider<?> provider) provider.onTaskInitialize();
        Object result = tryTransform(task, value, field.getType(), name);
        try {
            FieldUtils.writeField(field, task, result, true);
        } catch (IllegalAccessException e) {
            throw new YABuildException(e);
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
