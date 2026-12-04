package com.github.kostyasha.yabuild.api.io.field

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.TaskInstancesDependency
import com.github.kostyasha.yabuild.api.io.InputProvider
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.io.field.FieldsInitializer.InputPreparation
import com.github.kostyasha.yabuild.api.io.field.transform.FieldTransform
import com.github.kostyasha.yabuild.exceptions.TaskInputException
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.exceptions.inputFailure
import java.lang.reflect.Field
import java.util.ArrayList
import org.apache.commons.lang3.ClassUtils
import org.apache.commons.lang3.reflect.FieldUtils
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * Initializes and transforms to other types Task's fields.
 * input - objects specified by user in DSL
 * inputResulted - transformed inputs that must match Task's field type.
 */
open class SequentialFieldsInitializer(
    inputClasses: MutableList<Class<*>>,
    inputResultedClasses: MutableList<Class<*>>,
    transformers: MutableList<FieldTransform<*>>
) : FieldsInitializer {
    private val inputClasses: MutableList<Class<*>>
    private val inputResultedClasses: MutableList<Class<*>>
    private val transformers: MutableList<FieldTransform<*>>

    init {
        this.inputClasses = inputClasses
        this.inputResultedClasses = inputResultedClasses
        this.transformers = transformers
    }

    @Throws(YABuildException::class)
    override fun initializeFields(task: AbstractTask) {
        val properties = task.otherProperties
        if (properties != null) properties.forEach { (name: String?, value: Any?) -> bind(task, name, value) }
    }

    override fun planEarlyInputs(task: AbstractTask): MutableList<InputPreparation> {
        val properties = task.otherProperties
        if (properties == null) return mutableListOf<InputPreparation>()

        val inputs: MutableList<InputPreparation> = ArrayList()
        properties.forEach { (name: String?, value: Any?) ->
            val producers: MutableList<TaskInstance> = ArrayList()
            val field = inputField(task, name) ?: return@forEach
            val expandsFilePaths = ProductsProvider::class.java.isAssignableFrom(field.type)
            val ready = try {
                collectProducers(value, producers, expandsFilePaths)
            } catch (e: Exception) {
                throw task.inputFailure(field, value, "Could not determine input dependencies", e)
            }
            if (ready) {
                inputs.add(
                    InputPreparation(
                        field.name,
                        java.util.List.copyOf<TaskInstance>(producers),
                        Runnable { bind(task, name, value) })
                )
            }
        }
        return inputs
    }

    private fun inputField(task: AbstractTask, name: String?): Field? =
        name?.takeIf { it.isNotBlank() }?.let { FieldUtils.getField(task.javaClass, it, true) }
            ?.takeIf { it.isAnnotationPresent(Input::class.java) }

    private fun bind(task: AbstractTask, name: String?, value: Any?) {
        val field = inputField(task, name)
            ?: throw inputFailure(task.getFullPath(), task.declaration, name, null, value)
        if (value == null) throw task.inputFailure(field, null, "Configured input is null")
        try {
            if (value is InputProvider<*>) value.onTaskInitialize()
            FieldUtils.writeField(field, task, tryTransform(task, field, value), true)
        } catch (e: TaskInputException) {
            throw e
        } catch (e: Exception) {
            throw task.inputFailure(field, value, "Could not bind the input", e)
        }
    }

    private fun tryTransform(task: AbstractTask, field: Field, original: Any): Any {
        val targetClass = field.type
        val source = (original as? TaskInstance)?.fullPath
        var value = original
        var transformedToNull = false
        while (true) {
            val transformed = try {
                val transformer = transformers.firstOrNull { it.canTransform(value, targetClass) } ?: break
                transformer.transform(task, value)
            } catch (e: Exception) {
                val reason = if (source == null) "Could not transform the input" else "Could not transform the output of '$source'"
                throw task.inputFailure(field, value, reason, e)
            }
            log.debug("Field '{}' transformed '{}' -> '{}'.", field.name, value.javaClass.name,
                transformed?.javaClass?.name)
            if (transformed == null) {
                transformedToNull = true
                break
            }
            value = transformed
            if (value.javaClass == targetClass) break
        }

        if (!ClassUtils.isAssignable(value.javaClass, targetClass, true)) {
            throw task.inputFailure(field, if (transformedToNull) null else value,
                source?.let { "Value came from task '$it'" })
        }
        return value
    }

    private fun checkAllowedInputClass(value: Any) {
        var allowedClass = false
        for (cl in inputClasses) {
            if (cl.isAssignableFrom(value.javaClass)) {
                allowedClass = true
                break
            }
        }
        check(allowedClass) { "Unknown field type " + value.javaClass }
    }

    private fun checkAllowedResultedInput(field: Field) {
        val outputClass = field.getType()
        var allowedClass = false
        for (cl in inputResultedClasses) {
            if (cl.isAssignableFrom(outputClass)) {
                allowedClass = true
                break
            }
        }
        check(allowedClass) { "Unknown field type '" + outputClass.getName() + "'" }
    }

    companion object {
        private val log: Logger = LoggerFactory.getLogger(SequentialFieldsInitializer::class.java)

        private fun collectProducers(
            value: Any?,
            producers: MutableList<TaskInstance>,
            expandsFilePaths: Boolean
        ): Boolean {
            if (value is TaskInstance) {
                producers.add(value)
            } else if (value is TaskInstancesDependency) {
                producers.addAll(value.taskInstances)
            } else if (value is MutableCollection<*>) {
                for (element in value) {
                    if (!collectProducers(element, producers, expandsFilePaths)) return false
                }
            } else {
                // Opaque providers, closures and filesystem builders may rely on explicit depends().
                if (value is String) return !expandsFilePaths
                return value is Number || value is Boolean || value is Enum<*>
            }
            return true
        }
    }
}
