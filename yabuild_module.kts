import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module
import com.github.kostyasha.yabuild.tasks.EmptyTask
import com.github.kostyasha.yabuild.tasks.jvm.FatJarTask
import com.github.kostyasha.yabuild.tasks.jvm.JvmJarTask
import java.io.File

module {
    tasks {
        register("buildTools", JvmJarTask::class) {
            val bootstrap = File(AbstractTask::class.java.protectionDomain.codeSource.location.toURI())
            property("sources", listOf("build-support/BuildTasks.java"))
            property("classpath", listOf(bootstrap.path))
            property("javaOptions", listOf("-proc:none"))
            property("jarName", "build-tools.jar")
        }
        registerFromJar("docs", "//:buildTools", "selfbuild.BuildTasks\$Docs")
        register("test", EmptyTask::class) {
            depends("//extensions:test", "//tests:test")
        }
        val jars = listOf("//extensions:jar", "//groovy-dsl:jar", "//kotlin-dsl:jar", "//core:jar")
        register("fatJar", FatJarTask::class) {
            depends(jars)
            property("moduleJars", jars)
            property("classpathFile", "extensions/target/yabuild/runtime.classpath")
            property("jarName", "yabuild.jar")
            property("mainClass", "com.github.kostyasha.yabuild.commands.CLI")
        }
        registerFromJar("dist", "//:buildTools", "selfbuild.BuildTasks\$Distribution") {
            depends("test", "docs", "fatJar")
            property("moduleJars", jars)
        }
    }
}
