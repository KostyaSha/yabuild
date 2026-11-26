package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.dsl.TaskSpec
import com.github.kostyasha.yabuild.dsl.kts.TasksDsl
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KMutableProperty1
import kotlin.reflect.KProperty

fun TasksDsl.jvmJar(name: String, configure: JvmJarSpec.() -> Unit): TaskInstance =
    register(name, JvmJarTask::class, JvmJarSpec::class, configure)

fun TasksDsl.fatJar(name: String, configure: FatJarSpec.() -> Unit): TaskInstance =
    register(name, FatJarTask::class, FatJarSpec::class, configure)

class JvmJarSpec(task: TaskInstance) : TaskSpec(task) {
    private var sourcePaths by input(JvmJarTask::sources, emptyList())

    /** Sets a single source file or directory. */
    var source: String?
        get() = sourcePaths.singleOrNull()
        set(value) {
            sources(listOfNotNull(value))
        }

    /** Sets the complete list of source files and directories. */
    fun sources(paths: List<String>) {
        sourcePaths = paths.toList()
    }

    var resources by input(JvmJarTask::resources, emptyList())
    var jarName by input(JvmJarTask::jarName, null)
    var moduleJars by input(JvmJarTask::moduleJars, emptyList())
    var classpath by input(JvmJarTask::classpath, emptyList())
    var classpathFile by input(JvmJarTask::classpathFile, null)
    var kotlinCompilerClasspathFile by input(JvmJarTask::kotlinCompilerClasspathFile, null)
    var kotlinCompilerClasspath by input(JvmJarTask::kotlinCompilerClasspath, emptyList())
    var release by input(JvmJarTask::release, "17")
    var javaHome by input(JvmJarTask::javaHome, System.getProperty("java.home"))
    var javaOptions by input(JvmJarTask::javaOptions, emptyList())
    var kotlinOptions by input(JvmJarTask::kotlinOptions, emptyList())
}

class FatJarSpec(task: TaskInstance) : TaskSpec(task) {
    var jarName by input(FatJarTask::jarName, "")
    var mainClass by input(FatJarTask::mainClass, null)
    var moduleJars by input(FatJarTask::moduleJars, emptyList())
    var archives by input(FatJarTask::archives, emptyList())
    var manifestAttributes by input(FatJarTask::manifestAttributes, emptyMap())
    var classpathFile by input(FatJarTask::classpathFile, null)
}

private fun <V> input(field: KMutableProperty1<*, V>, default: V): ReadWriteProperty<TaskSpec, V> =
    object : ReadWriteProperty<TaskSpec, V> {
        @Suppress("UNCHECKED_CAST")
        override fun getValue(thisRef: TaskSpec, property: KProperty<*>): V =
            thisRef.getOtherProperties()[field.name] as V? ?: default

        override fun setValue(thisRef: TaskSpec, property: KProperty<*>, value: V) {
            if (value == null) thisRef.getOtherProperties().remove(field.name)
            else thisRef.propertyMissing(field.name, value)
        }
    }
