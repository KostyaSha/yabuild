package com.github.kostyasha.yabuild.dsl;

import com.github.kostyasha.yabuild.api.TaskVersionStrategy;
import com.github.kostyasha.yabuild.build.ImplementationClasses;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marker for Task. Could be used for docs generation later.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
public @interface Task {
    /** Derive the implementation version from the task class and its helper classes. */
    int AUTO_VERSION = Integer.MIN_VALUE;

    /**
     * Allows task to make custom DSL methods for fields definition.
     */
    Class<? extends TaskSpec> value() default TaskSpec.class;

    /**
     * That means that Task handles task dir content,
     * and it wouldn't be deleted between task runs.
     */
    boolean incremental() default false;

    /**
     * Use {@link #AUTO_VERSION} for automatic implementation tracking, or set a manual
     * version and increment it when the implementation changes. Inputs are tracked in both modes.
     */
    int version() default AUTO_VERSION;

    /** Implementation fingerprints to compute when {@link #version()} is automatic. */
    Class<? extends TaskVersionStrategy> strategy() default ImplementationClasses.class;
}
