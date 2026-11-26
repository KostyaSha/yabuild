import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module
import com.github.kostyasha.yabuild.tasks.jvm.JvmJarTask

module {
    tasks {
        register("jar", JvmJarTask::class) {
            property("sources", listOf("src/main/java"))
            property("resources", listOf("src/main/resources"))
            property("classpathFile", "target/yabuild/runtime.classpath")
            property("javaOptions", listOf("-proc:none"))
            val jars = listOf("//groovy-dsl:jar", "//kotlin-dsl:jar", "//core:jar")
            depends(jars)
            property("moduleJars", jars)
        }
        registerFromJar("test", "//:buildTools", "selfbuild.BuildTasks\$ModuleTest") {
            val jars = listOf("//groovy-dsl:jar", "//kotlin-dsl:jar", "//core:jar", "//tests:jar")
            depends("jar", jars)
            property("moduleJars", jars)
        }
    }
}
