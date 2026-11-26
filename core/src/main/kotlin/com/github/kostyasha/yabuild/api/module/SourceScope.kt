package com.github.kostyasha.yabuild.api.module

import com.fasterxml.jackson.annotation.JsonIgnore

enum class SourceScopeKind {
    MAIN, TEST
}

/** Source and resource directories relative to the owning module. */
data class SourceScope(
    val name: String,
    val kind: SourceScopeKind,
    val java: List<String>,
    val kotlin: List<String>,
    val resources: List<String>
) {
    @get:JsonIgnore
    val sources: List<String> get() = (java + kotlin).distinct()
}
