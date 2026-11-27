package com.github.kostyasha.yabuild.tasks

import com.github.kostyasha.yabuild.dsl.TaskSpec
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KMutableProperty1
import kotlin.reflect.KProperty

internal fun <V> input(field: KMutableProperty1<*, V>, default: V): ReadWriteProperty<TaskSpec, V> =
    object : ReadWriteProperty<TaskSpec, V> {
        @Suppress("UNCHECKED_CAST")
        override fun getValue(thisRef: TaskSpec, property: KProperty<*>): V =
            thisRef.getOtherProperties()[field.name] as V? ?: default

        override fun setValue(thisRef: TaskSpec, property: KProperty<*>, value: V) {
            if (value == null) thisRef.getOtherProperties().remove(field.name)
            else thisRef.propertyMissing(field.name, value)
        }
    }
