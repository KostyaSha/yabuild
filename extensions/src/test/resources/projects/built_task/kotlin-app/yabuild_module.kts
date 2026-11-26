import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module

module {
    isolation = IsolationMode.NONE
    tasks {
        registerFromJar("compile", "//tools:jar", "fixture.tools.GreetingTask") {
            property("who", "kotlin")
        }
        registerFromJar("shared", "//tools:jar", "fixture.tools.GreetingTask") {
            property("who", "shared")
        }
        registerFromJar("private", "//tools:jar", "fixture.tools.GreetingTask") {
            isolation = IsolationMode.CLASSLOADER
            property("who", "private")
            depends("compile")
        }
    }
}
