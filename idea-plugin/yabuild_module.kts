import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.filter.IncludeFilter
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.tasks.java.sync
import com.github.kostyasha.yabuild.tasks.jvm.jvmJar
import com.github.kostyasha.yabuild.tasks.zip
import java.io.File

@Task
class CheckIdeaSdk : AbstractTask() {
    override val isAlwaysRun = true

    override fun doBuild() {
        val sdk = installation()
            ?: throw YABuildException("Set IDEA_HOME to the IntelliJ IDEA installation containing lib/ and plugins/ (Contents on macOS).")
        if (!sdk.isDirectory) throw YABuildException("IDEA_HOME must point to an existing IntelliJ IDEA SDK directory: $sdk")

        val missing = libraryGroups.filter { jars(sdk, it).isEmpty() }
        if (missing.isNotEmpty()) {
            val paths = missing.joinToString { it.joinToString(" or ") }
            throw YABuildException("IDEA_HOME does not point to a complete IntelliJ IDEA SDK at $sdk. Missing SDK JARs in $paths.")
        }
    }

    companion object {
        private val libraryGroups = listOf(
            listOf("lib"),
            listOf("plugins/java/lib", "plugins/java/lib/modules"),
            listOf("plugins/Kotlin/lib"),
            listOf("plugins/junit/lib"),
            listOf("plugins/platform-testRunner-plugin/lib/modules")
        )

        fun installation(): File? = System.getenv("IDEA_HOME")?.takeIf(String::isNotBlank)?.let(::File)?.absoluteFile

        fun classpath(sdk: File?): List<String> =
            sdk?.let { jars(it, libraryGroups.flatten()).map(File::getAbsolutePath).sorted() }.orEmpty()

        private fun jars(sdk: File, directories: List<String>): List<File> =
            directories.flatMap { sdk.resolve(it).listFiles().orEmpty().asList() }
                .filter { it.isFile && it.extension == "jar" }
    }
}

val sdk = CheckIdeaSdk.installation()
val sdkJdk = sdk?.let {
    listOf("jbr/Contents/Home", "jbr").map(it::resolve).firstOrNull { jdk ->
        jdk.resolve("bin/javac").isFile || jdk.resolve("bin/javac.exe").isFile
    }
}

val mainResources = "src/main/resources"
val taskSourceResources = "target/task-sources"

sourceScopes {
    main {
        java("src/main/java")
        resources(mainResources)
    }
}

tasks {
    val checkSdk = register("checkSdk", CheckIdeaSdk::class)
    val taskSources = sync("taskSources") {
        val extensions = checkNotNull(dir("../extensions/src/main").get().get())
        val java = extensions.resolve("java")
        val sources = java.resolve("com/github/kostyasha/yabuild/tasks").walkTopDown()
            .filter { it.isFile && it.extension == "java" }
            .map { Product.newProduct(it, "yabuild-task-sources/" + it.relativeTo(java).invariantSeparatorsPath) }
            .toList()
        val descriptor = "META-INF/yabuild/com.github.kostyasha.yabuild.api.AbstractTask"
        from = sources + Product.newProduct(extensions.resolve("resources/$descriptor"), "yabuild-task-sources/$descriptor")
        to = dir(taskSourceResources)
    }
    val pluginJar = jvmJar("jar") {
        depends(checkSdk, taskSources)
        fromScope("main")
        resources = listOf(mainResources, taskSourceResources)
        jarName = "yabuild-idea.jar"
        javaOptions = listOf("-proc:none")
        javaHome = System.getenv("IDEA_JAVA_HOME") ?: sdkJdk?.absolutePath ?: javaHome
        classpath = CheckIdeaSdk.classpath(sdk)
    }
    val pluginZip = zip("zip") {
        val cli = task("//:fatJar")
        depends(pluginJar, cli, task("//:cli"))
        name = "yabuild-idea-plugin"
        from = productsBuilder().also { builder ->
            builder.actions += object : IncludeFilter {
                override fun apply(products: MutableList<Product>, baseDir: File?) {
                    products += Product.newProduct((pluginJar.task.output as Product).srcFile, "yabuild/lib/yabuild-idea.jar")
                    products += Product.newProduct((cli.task.output as Product).srcFile, "yabuild/cli/yabuild.jar")
                }
            }
        }
    }
    sync("dist") {
        from = listOf(pluginZip)
        to = dir("target/plugin")
    }
}
