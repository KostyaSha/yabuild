import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.project

project {
    debug = false
    listOf("core", "groovy-dsl", "kotlin-dsl", "tests", "extensions").forEach { includeModule(it) }
}
