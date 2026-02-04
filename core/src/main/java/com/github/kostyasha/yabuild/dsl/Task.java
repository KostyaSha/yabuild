package com.github.kostyasha.yabuild.dsl;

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
     * Sometimes after changing task logic we want rebuild task from previous version.
     * This counter is manual, you need increase it to get task rebuild.
     */
    int version() default 0;
}
