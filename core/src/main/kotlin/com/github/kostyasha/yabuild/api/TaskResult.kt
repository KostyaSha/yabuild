package com.github.kostyasha.yabuild.api

enum class TaskResult(message: String, ordinal: Int) {
    //    SKIP("SKIP", 4),
    UPTODATE("UPTODATE", 3),
    SUCCESS("SUCCESS", 2),
    FAIL("FAIL", 1);

    val message: String?
    private val rank: Int
    fun getOrdinal() = rank

    init {
        this.message = message
        this.rank = ordinal
    }
}
