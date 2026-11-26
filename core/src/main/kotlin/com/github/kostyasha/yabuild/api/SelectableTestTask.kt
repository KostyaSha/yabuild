package com.github.kostyasha.yabuild.api

/** A test task that can run a single test selected by the runner's ID. */
interface SelectableTestTask {
    fun selectTest(id: String)
}
