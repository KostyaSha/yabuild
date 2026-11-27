import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.filter.IncludeFilter
import com.github.kostyasha.yabuild.tasks.java.SyncTask
import com.github.kostyasha.yabuild.tasks.java.sync
import com.github.kostyasha.yabuild.tasks.jvm.jvmJar
import com.github.kostyasha.yabuild.tasks.zip
import java.io.File

val sdk = System.getenv("IDEA_HOME")?.takeIf(String::isNotBlank)?.let(::File)
val sdkJdk = sdk?.let {
    listOf("jbr/Contents/Home", "jbr").map(it::resolve).firstOrNull { jdk ->
        jdk.resolve("bin/javac").isFile || jdk.resolve("bin/javac.exe").isFile
    }
}

tasks {
    val taskSources = register("taskSources", SyncTask::class) {
        val extensions = file("../extensions/src/main")
        val java = extensions.resolve("java")
        val sources = java.resolve("com/github/kostyasha/yabuild/tasks").walkTopDown()
            .filter { it.isFile && it.extension == "java" }
            .map { Product.newProduct(it, "yabuild-task-sources/" + it.relativeTo(java).invariantSeparatorsPath) }
            .toList()
        val descriptor = "META-INF/yabuild/com.github.kostyasha.yabuild.api.AbstractTask"
        property("from", sources + Product.newProduct(extensions.resolve("resources/$descriptor"), "yabuild-task-sources/$descriptor"))
        property("to", dir("target/task-sources"))
    }
    val pluginJar = jvmJar("jar") {
        depends(taskSources)
        source = "src/main/java"
        resources = listOf("src/main/resources", "target/task-sources")
        jarName = "yabuild-idea.jar"
        javaOptions = listOf("-proc:none")
        javaHome = System.getenv("IDEA_JAVA_HOME") ?: sdkJdk?.absolutePath ?: javaHome
        classpath = listOf("lib", "plugins/java/lib", "plugins/java/lib/modules", "plugins/platform-testRunner-plugin/lib/modules")
            .flatMap { sdk?.resolve(it)?.listFiles().orEmpty().asList() }
            .filter { it.isFile && it.extension == "jar" }
            .map { it.absolutePath }
            .sorted()
    }
    val pluginZip = zip("zip") {
        val cli = task("//:fatJar")
        depends(pluginJar, cli)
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
