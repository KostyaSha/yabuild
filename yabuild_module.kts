import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.tasks.EmptyTask
import com.github.kostyasha.yabuild.tasks.jvm.fatJar
import com.github.kostyasha.yabuild.tasks.jvm.jvmJar
import java.io.File

tasks {
    jvmJar("buildTools") {
        val bootstrap = File(AbstractTask::class.java.protectionDomain.codeSource.location.toURI())
        source = "build-support/BuildTasks.java"
        classpath = listOf(bootstrap.path)
        javaOptions = listOf("-proc:none")
        jarName = "build-tools.jar"
    }
    registerFromJar("docs", "//:buildTools", "selfbuild.BuildTasks\$Docs")
    register("test", EmptyTask::class) {
        depends("//extensions:test", "//tests:test")
    }
    val jars = listOf("//extensions:jar", "//groovy-dsl:jar", "//kotlin-dsl:jar", "//core:jar")
    fatJar("fatJar") {
        depends(jars)
        moduleJars = jars
        classpathFile = "extensions/target/yabuild/runtime.classpath"
        jarName = "yabuild.jar"
        mainClass = "com.github.kostyasha.yabuild.commands.CLI"
    }
    registerFromJar("dist", "//:buildTools", "selfbuild.BuildTasks\$Distribution", inputs = mapOf("moduleJars" to jars)) {
        depends("test", "docs", "fatJar")
    }
}
