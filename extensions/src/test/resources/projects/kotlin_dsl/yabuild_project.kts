import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.project

project {
    isolation = IsolationMode.CLASSLOADER
    debug = false
}
