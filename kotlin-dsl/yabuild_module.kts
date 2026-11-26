import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module
import com.github.kostyasha.yabuild.tasks.jvm.JvmJarTask

module {
    tasks {
        register("jar", JvmJarTask::class) {
            property("sources", listOf("src/main/kotlin"))
            property("resources", listOf("src/main/resources"))
            property("classpathFile", "target/yabuild/runtime.classpath")
            property("kotlinCompilerClasspathFile", "target/yabuild/runtime.classpath")
            val jars = listOf("//core:jar")
            depends(jars)
            property("moduleJars", jars)
        }
    }
}
