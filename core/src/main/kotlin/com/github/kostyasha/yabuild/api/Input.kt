package com.github.kostyasha.yabuild.api

import java.lang.annotation.Inherited

@Target(
    AnnotationTarget.FUNCTION,
    AnnotationTarget.PROPERTY_GETTER,
    AnnotationTarget.PROPERTY_SETTER,
    AnnotationTarget.FIELD
)
@Inherited
@Retention(AnnotationRetention.RUNTIME)
annotation class Input(
    /**
     * If use didn't define this variable for task execution will fail.
     * `required = false`, means that field during task execution is optional.
     */
    val required: Boolean = true,
    /**
     * Required for using passwords as inputs or debug flags.
     * We don't want re-trigger build because of debug field was passed.
     * In this case field shouldn't influence on task result,
     * for debug field adds only additional log output.
     */
    val ignoreChangeStatus: Boolean = false,
    /**
     * Forbids field serialization as a task state.
     * I.e. for passwords.
     */
    val serializable: Boolean = true,
    /** The input contains task paths whose outputs supply products to this task. */
    val taskPaths: Boolean = false
)
