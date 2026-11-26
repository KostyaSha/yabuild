import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module

module {
    tasks {
        registerFromJar("jar", "//:buildTools", "selfbuild.BuildTasks\$ModuleJar") {
            val jars = listOf("//core:jar")
            depends(jars)
            property("moduleJars", jars)
            property("kotlin", true)
        }
    }
}
