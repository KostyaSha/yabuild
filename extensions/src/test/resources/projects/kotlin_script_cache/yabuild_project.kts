import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.project

project {
    debug = System.getProperty("yabuild.test.kotlin.script.mode") == "verbose"
}
