package com.github.kostyasha.yabuild.exceptions

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.dsl.TaskDeclaration
import java.io.File
import java.lang.reflect.Field
import java.nio.file.Path
import org.apache.commons.lang3.exception.ExceptionUtils

internal class TaskInputException(
    val taskPath: String,
    val diagnostic: String,
    val declaration: TaskDeclaration?,
    cause: Throwable?
) : YABuildException("$taskPath: $diagnostic", cause)

internal fun Throwable.taskInputCause(): TaskInputException? =
    ExceptionUtils.getThrowableList(this).filterIsInstance<TaskInputException>().firstOrNull()

internal fun AbstractTask.inputFailure(field: Field, value: Any?, reason: String? = null, cause: Throwable? = null) =
    inputFailure(getFullPath(), declaration, field.name, field, value, reason, cause)

internal fun inputFailure(
    taskPath: String,
    declaration: TaskDeclaration?,
    name: String?,
    field: Field?,
    value: Any?,
    reason: String? = null,
    cause: Throwable? = null,
    expected: String = field?.genericType?.typeName ?: "a declared @Input field"
): TaskInputException {
    val redacted = field?.getAnnotation(Input::class.java)?.serializable == false
    val visibleCause = cause.takeUnless { redacted }
    val diagnostic = buildString {
        append("Input '${name ?: "<unnamed>"}' expected $expected, received ")
        append(if (redacted && value != null) "<redacted> (${value.javaClass.typeName})" else safeDescription(value))
        if (reason != null) append(". $reason")
        if (visibleCause != null) append(": ").append(ExceptionUtils.getRootCause(visibleCause) ?: visibleCause)
    }
    return TaskInputException(taskPath, diagnostic, declaration, visibleCause)
}

private fun safeDescription(value: Any?): String =
    try {
        describe(value)
    } catch (_: Exception) {
        value?.javaClass?.typeName ?: "null"
    }

private fun describe(value: Any?, showElements: Boolean = true): String {
    if (value == null) return "null"
    val type = value.javaClass.typeName
    val preview = when (value) {
        is String -> quote(value)
        is Char -> quote(value.toString())
        is Number, is Boolean -> value.toString()
        is Enum<*> -> value.name
        is File -> quote(value.path)
        is Path -> quote(value.toString())
        is TaskInstance -> "task '${value.fullPath}'"
        is Collection<*> -> if (showElements) {
            value.take(4).joinToString(", ", "[", if (value.size > 4) ", …]" else "]") { describe(it, false) }
        } else null
        else -> null
    }
    return if (preview == null) type else "$preview ($type)"
}

private fun quote(text: String): String =
    "\"" + text.take(100).replace("\\", "\\\\").replace("\"", "\\\"")
        .replace("\r", "\\r").replace("\n", "\\n").replace("\t", "\\t") +
        (if (text.length > 100) "…\"" else "\"")
