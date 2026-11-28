package com.github.kostyasha.yabuild.api

/** A boolean feature shared by all projects in the running JVM. */
data class FeatureFlag(val name: String, val enabledByDefault: Boolean) {
    val propertyName: String get() = "yabuild.feature.$name"
}

object Features {
    /** Recompute checksums even when the saved modification time and file size match. */
    @JvmField
    val IGNORE_MATCHING_MTIME = FeatureFlag("ignoreMatchingMtime", enabledByDefault = false)

    /** Read the current JVM property override, falling back to the feature's default. */
    @JvmStatic
    fun isEnabled(feature: FeatureFlag): Boolean =
        System.getProperty(feature.propertyName)?.toBooleanStrictOrNull() ?: feature.enabledByDefault
}
