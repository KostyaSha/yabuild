package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.TaskVersionStrategy
import com.github.kostyasha.yabuild.build.ImplementationClasses
import java.lang.annotation.Inherited
import kotlin.reflect.KClass

/**
 * Marker for Task. Could be used for docs generation later.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@Inherited
annotation class Task(
    /**
     * Allows task to make custom DSL methods for fields definition.
     */
    val value: KClass<out TaskSpec> = TaskSpec::class,
    /**
     * That means that Task handles task dir content,
     * and it wouldn't be deleted between task runs.
     */
    val incremental: Boolean = false,
    /**
     * Use [.AUTO_VERSION] for automatic implementation tracking, or set a manual
     * version and increment it when the implementation changes. Inputs are tracked in both modes.
     */
    val version: Int = AUTO_VERSION,
    /** Implementation fingerprints to compute when [.version] is automatic.  */
    val strategy: KClass<out TaskVersionStrategy> = ImplementationClasses::class,
    /** Additional input or output types whose class identity is shared with the build script. */
    val sharedTypes: Array<KClass<*>> = []
) {
    companion object {
        /** Derive the implementation version from the task class and its helper classes.  */
        const val AUTO_VERSION: Int = Int.MIN_VALUE
    }
}
