import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.tasks.jvm.fatJar
import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

@Task
class DependencyJars : AbstractTask() {
    @Output
    lateinit var jars: List<Product>

    override fun doBuild() {
        jars = listOf("dependency-one.jar", "dependency-two.jar")
            .map { Product.newProduct(getModule().file(it)).fingerprint() }
    }
}

tasks {
    register("dependencies", DependencyJars::class)
    jvmJar("library") {
        source = "code/Hello.java"
        resources = listOf("assets")
        release = "11"
        jarName = "library.jar"
    }
    jvmJar("extras") {
        sources(listOf("code/First.java", "code/Second.java"))
        jarName = "extras.jar"
    }
    fatJar("bundle") {
        depends("library", "extras", "dependencies")
        moduleJars = listOf("library", "extras", "dependencies")
        archives = listOf("external.jar")
        jarName = "application.jar"
        mainClass = "Hello"
        manifestAttributes = mapOf("Implementation-Title" to "Test application")
    }
}
