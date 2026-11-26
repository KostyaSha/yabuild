package com.github.kostyasha.yabuild.api.io.field

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.TaskInstancesDependency
import com.github.kostyasha.yabuild.api.io.InputProvider
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.io.field.FieldsInitializer.InputPreparation
import com.github.kostyasha.yabuild.api.io.field.transform.FieldTransform
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.lang.reflect.Field
import java.util.ArrayList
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
            val field = FieldUtils.getField(task.javaClass, name, true)
            if (field == null || !field.isAnnotationPresent(Input::class.java)) return@forEach
            val expandsFilePaths = ProductsProvider::class.java.isAssignableFrom(field.getType())
            if (collectProducers(value, producers, expandsFilePaths)) {
                inputs.add(
                    InputPreparation(
                        name!!,
                        java.util.List.copyOf<TaskInstance>(producers),
                        Runnable { bind(task, name, value) })
                )
            }
        }
        return inputs
    }

    private fun bind(task: AbstractTask, name: String?, value: Any?) {
        if (value == null) throw YABuildException("Field '" + name + "' has null value")
        val field = FieldUtils.getField(task.javaClass, name, true)
        check(!(field == null || !field.isAnnotationPresent(Input::class.java))) { "Unknown field: '" + name + "' for task: '" + task.taskName + "'" }
        if (value is InputProvider<*>) value.onTaskInitialize()
        val result = tryTransform(task, value, field.getType(), name)
        try {
            FieldUtils.writeField(field, task, result, true)
        } catch (e: IllegalAccessException) {
            throw YABuildException(e)
        }
    }

    @Throws(YABuildException::class)
    private fun tryTransform(
        task: AbstractTask,
        value: Any,
        targetClass: Class<*>,
        fieldName: String?
    ): Any {
        // transform single object
        var value = value
        var tryTransform = true
        while (tryTransform) {
            tryTransform = false

            for (transformer in transformers) {
                try {
                    if (transformer.canTransform(value, targetClass)) {
                        val newValue: Any? = transformer.transform(task, value)
                        if (newValue == null) {
                            log.error(
                                "Field '{}' transformed '{}' -> '{}'.", fieldName, value.javaClass.getName(),
                                newValue
                            )
                            break
                        } else {
                            log.debug(
                                "Field '{}' transformed '{}' -> '{}'.", fieldName, value.javaClass.getName(),
                                newValue.javaClass.getName()
                            )
                        }
                        value = newValue
                        // i.e. TaskInstance is converted to Object from @Output,
                        // then it may be converted to required field.
                        if (value.javaClass != targetClass) {
                            tryTransform = true
                        }
                        break
                    }
                } catch (t: Throwable) {
                    log.error("Transform query failed for '" + fieldName + "'.")
                    throw t
                }
            }
        }

        if (!targetClass.isAssignableFrom(value.javaClass)) {
            throw YABuildException(
                "Can't transform field '" + fieldName +
                        "' from class '" + value.javaClass.getName() +
                        "' to class '" + targetClass.getName() + "'"
            )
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
