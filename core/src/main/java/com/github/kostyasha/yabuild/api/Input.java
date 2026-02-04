package com.github.kostyasha.yabuild.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.METHOD, ElementType.FIELD})
@Inherited
@Retention(RetentionPolicy.RUNTIME)
public @interface Input {
    /**
     * If use didn't define this variable for task execution will fail.
     * `required = false`, means that field during task execution is optional.
     */
    boolean required() default true;

    /**
     * Required for using passwords as inputs or debug flags.
     * We don't want re-trigger build because of debug field was passed.
     * In this case field shouldn't influence on task result,
     * for debug field adds only additional log output.
     */
    boolean ignoreChangeStatus() default false;

    /**
     * Forbids field serialization as a task state.
     * I.e. for passwords.
     */
    boolean serializable() default true;
}
