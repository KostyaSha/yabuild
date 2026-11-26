import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module
import com.github.kostyasha.yabuild.tasks.EmptyTask
import java.io.File

@Task
class CompileBuildTools : AbstractTask() {
    @Output
    lateinit var toolsJar: Product

    override val isAlwaysRun: Boolean get() = true

    override fun doBuild() {
        val project = getModule().project
        val bootstrap = File(AbstractTask::class.java.protectionDomain.codeSource.location.toURI())
        val bin = File(System.getProperty("java.home"), "bin")
        val classes = dir("classes").apply { mkdirs() }
        val jar = file("build-tools.jar")
        fun exec(tool: String, vararg args: String) {
            val executable = if (File.separatorChar == '\\') "$tool.exe" else tool
            val process = ProcessBuilder(listOf(File(bin, executable).path) + args)
                .directory(project.projectDir).inheritIO().start()
            check(process.waitFor() == 0) { "$tool failed" }
        }
        exec("javac", "--release", "17", "-proc:none", "-cp", bootstrap.path,
            "-d", classes.absolutePath, "build-support/BuildTasks.java")
        exec("jar", "--create", "--file", jar.absolutePath, "-C", classes.absolutePath, ".")
        toolsJar = Product.newProduct(jar).fingerprint()
    }
}

module {
    tasks {
        register("buildTools", CompileBuildTools::class)
        registerFromJar("docs", "//:buildTools", "selfbuild.BuildTasks\$Docs")
        register("test", EmptyTask::class) {
            depends("//extensions:test", "//tests:test")
        }
        registerFromJar("dist", "//:buildTools", "selfbuild.BuildTasks\$Distribution") {
            val jars = listOf("//extensions:jar", "//groovy-dsl:jar", "//kotlin-dsl:jar", "//core:jar")
            depends("test", "docs", jars)
            property("moduleJars", jars)
        }
    }
}
