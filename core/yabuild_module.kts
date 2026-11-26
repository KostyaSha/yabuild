import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module
import com.github.kostyasha.yabuild.tasks.jvm.JvmJarTask

module {
    tasks {
        register("jar", JvmJarTask::class) {
            property("sources", listOf("src/main/kotlin"))
            property("resources", listOf("src/main/resources"))
            property("classpathFile", "target/yabuild/runtime.classpath")
            property("kotlinCompilerClasspathFile", "../kotlin-dsl/target/yabuild/runtime.classpath")
            property("kotlinOptions", listOf("-Xjvm-default=all"))
        }
    }
}
