package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.SourceScope
import com.github.kostyasha.yabuild.api.module.SourceScopeKind
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.nio.file.Path

class SourceScopesSpec internal constructor(private val module: Module) {
    @JvmName("configureMain")
    fun main(configure: SourceScopeSpec.() -> Unit) = scope("main", SourceScopeKind.MAIN, configure)

    @JvmName("configureTest")
    fun test(configure: SourceScopeSpec.() -> Unit) = scope("test", SourceScopeKind.TEST, configure)

    @JvmName("configureScope")
    fun scope(name: String, kind: SourceScopeKind, configure: SourceScopeSpec.() -> Unit) {
        require(name.isNotBlank()) { "Source scope name must not be blank" }
        val existing = module.sourceScopes[name]
        if (existing != null && existing.kind != kind) {
            throw YABuildException("Source scope '$name' in ${module.getPath()} already has kind ${existing.kind}")
        }
        val spec = SourceScopeSpec(existing).apply(configure)
        module.setSourceScope(spec.snapshot(name, kind))
    }

    fun main(action: Any) = scope("main", SourceScopeKind.MAIN, action)
    fun test(action: Any) = scope("test", SourceScopeKind.TEST, action)

    fun scope(name: String, kind: SourceScopeKind, action: Any) {
        scope(name, kind) { ScriptActions.configure(action, this, module) }
    }
}

class SourceScopeSpec internal constructor(existing: SourceScope?) {
    private val java = existing?.java.orEmpty().toMutableSet()
    private val kotlin = existing?.kotlin.orEmpty().toMutableSet()
    private val resources = existing?.resources.orEmpty().toMutableSet()

    fun java(vararg paths: String) { java.addAll(paths.map(::relativePath)) }
    fun kotlin(vararg paths: String) { kotlin.addAll(paths.map(::relativePath)) }
    fun resources(vararg paths: String) { resources.addAll(paths.map(::relativePath)) }

    internal fun snapshot(name: String, kind: SourceScopeKind) =
        SourceScope(name, kind, java.toList(), kotlin.toList(), resources.toList())

    private fun relativePath(value: String): String {
        val path = Path.of(value.replace('\\', '/')).normalize()
        require(value.isNotBlank() && !path.isAbsolute && !value.contains(':') && !path.startsWith("..")) {
            "Source directory must be relative to its module: '$value'"
        }
        return path.toString().replace('\\', '/').ifEmpty { "." }
    }
}
