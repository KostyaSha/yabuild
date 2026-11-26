package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.dsl.TaskSpec
import com.github.kostyasha.yabuild.dsl.kts.TasksDsl
import com.github.kostyasha.yabuild.tasks.java.JarTask
import com.github.kostyasha.yabuild.tasks.java.JarTaskSpec
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KMutableProperty1
import kotlin.reflect.KProperty

fun TasksDsl.jvmJar(name: String, configure: JvmJarSpec.() -> Unit): TaskInstance =
    register(name, JvmJarTask::class, JvmJarSpec::class, configure)

fun TasksDsl.fatJar(name: String, configure: FatJarSpec.() -> Unit): TaskInstance =
    register(name, FatJarTask::class, FatJarSpec::class, configure)

fun TasksDsl.jar(name: String, configure: JarTaskSpec.() -> Unit): TaskInstance =
    register(name, JarTask::class, JarTaskSpec::class, configure)

open class JvmCompileSpec(task: TaskInstance) : TaskSpec(task) {
    private var sourcePaths by input(JvmSourceTask::sources, emptyList())
    var sourceScope by input(JvmSourceTask::sourceScope, null)

    fun fromScope(name: String) {
        sourceScope = name
    }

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

    var moduleJars by input(JvmSourceTask::moduleJars, emptyList())
    var classpath by input(JvmSourceTask::classpath, emptyList())
    var classpathFile by input(JvmSourceTask::classpathFile, null)
    var kotlinCompilerClasspathFile by input(JvmSourceTask::kotlinCompilerClasspathFile, null)
    var kotlinCompilerClasspath by input(JvmSourceTask::kotlinCompilerClasspath, emptyList())
    var kotlinCompilerJars by input(JvmSourceTask::kotlinCompilerJars, emptyList())
    var release by input(JvmSourceTask::release, "17")
    var javaHome by input(JvmSourceTask::javaHome, System.getProperty("java.home"))
    var javaOptions by input(JvmSourceTask::javaOptions, emptyList())
    var kotlinOptions by input(JvmSourceTask::kotlinOptions, emptyList())
}

class JvmJarSpec(task: TaskInstance) : JvmCompileSpec(task) {
    var resources by input(JvmJarTask::resources, null)
    var jarName by input(JvmJarTask::jarName, null)
}

class FatJarSpec(task: TaskInstance) : TaskSpec(task) {
    var jarName by input(FatJarTask::jarName, "")
    var mainClass by input(FatJarTask::mainClass, null)
    var moduleJars by input(FatJarTask::moduleJars, emptyList())
    var archives by input(FatJarTask::archives, emptyList())
    var manifestAttributes by input(FatJarTask::manifestAttributes, emptyMap())
    var classpathFile by input(FatJarTask::classpathFile, null)
}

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
