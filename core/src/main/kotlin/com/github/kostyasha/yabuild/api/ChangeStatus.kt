package com.github.kostyasha.yabuild.api

enum class ChangeStatus(level: Int, text: String) {
    ALWAYSRUN(0, "ALWAYSRUN"),
    NEW(1, "NEW"),  // didn't exist on previous run
    CHANGED(2, "CHANGED"),  // changes found
    UPTODATE(3, "UP-TO DATE"),  // no changes
    NOINPUT(4, "NO-INPUT"),
    IGNORE(5, "IGNORE"); // i.e. secret no influence

    @JvmField
    val level: Int
    @JvmField
    val text: String?

    init {
        this.level = level
        this.text = text
    }
}
