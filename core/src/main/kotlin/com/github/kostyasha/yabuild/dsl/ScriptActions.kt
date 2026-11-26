package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.module.Module
import java.util.ServiceLoader

/** Lets configuration languages execute deferred actions with a task or spec as receiver. */
interface ScriptActionProvider {
    val actionType: Class<*>
    fun invoke(action: Any, receiver: Any, module: Module?, arguments: Array<out Any?>): Any?
}

object ScriptActions {
    private val providers by lazy { ServiceLoader.load(ScriptActionProvider::class.java).toList() }
    fun supports(value: Any?) = providers.any { it.actionType.isInstance(value) }

    fun invoke(action: Any, receiver: Any, vararg arguments: Any?) =
        configure(action, receiver, null, *arguments)

    fun configure(action: Any, receiver: Any, module: Module?, vararg arguments: Any?): Any? {
        val provider = providers.firstOrNull { it.actionType.isInstance(action) }
            ?: throw IllegalArgumentException("No script action provider for ${action.javaClass.name}")
        return provider.invoke(action, receiver, module, arguments)
    }
}
