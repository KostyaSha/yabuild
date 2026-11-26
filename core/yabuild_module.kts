import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module

module {
    tasks {
        registerFromJar("jar", "//:buildTools", "selfbuild.BuildTasks\$ModuleJar") {
            property("kotlin", true)
        }
    }
}
