package com.github.kostyasha.yabuild.dsl

/** DSL shared by project plugins that provide named Maven coordinates. */
interface DependencyCatalog {
    fun library(alias: String): String
    fun bundle(alias: String): List<String>
}
