import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.project
import com.github.kostyasha.yabuild.plugins.clean.CleanProjectPlugin

project {
    services { apply(CleanProjectPlugin::class.java).named("clean") }
    includeModule("first")
    includeModule("second")
}
