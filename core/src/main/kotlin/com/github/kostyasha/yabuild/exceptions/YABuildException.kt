package com.github.kostyasha.yabuild.exceptions

/**
 * Root of all tool exception.
 * Each exception may/should provide details.
 */
open class YABuildException : RuntimeException {
    constructor(t: Throwable?) : super(t)

    constructor(s: String?, t: Throwable?) : super(s, t)

    constructor(s: String?) : super(s)
}
