import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module

module {
    tasks {
        registerFromJar("jar", "//:buildTools", "selfbuild.BuildTasks\$ModuleJar") {
            val jars = listOf("//core:jar")
            depends(jars)
            property("moduleJars", jars)
        }
        registerFromJar("test", "//:buildTools", "selfbuild.BuildTasks\$ModuleTest") {
            val jars = listOf("//groovy-dsl:jar", "//core:jar")
            depends("jar", jars)
            property("moduleJars", jars)
        }
    }
}
