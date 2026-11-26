import com.github.kostyasha.yabuild.dsl.DependencyCatalog
import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask
import com.github.kostyasha.yabuild.tasks.maven.MavenResolution
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.tasks.EmptyTask
import com.github.kostyasha.yabuild.tasks.jvm.fatJar
import com.github.kostyasha.yabuild.tasks.ZipTask
import com.github.kostyasha.yabuild.tasks.java.SyncTask

val libs = plugins.named("libs", DependencyCatalog::class.java)

tasks {
    val runtimeDependencies = listOf("extensions", "core", "groovy", "kotlin").flatMap { libs.bundle(it) }
    register("runtime-deps", MavenRepoTask::class) {
        MavenRepoTask::artifacts setTo runtimeDependencies
        MavenRepoTask::resolution setTo MavenResolution.TRANSITIVE
    }
    register("test-deps", MavenRepoTask::class) {
        MavenRepoTask::artifacts setTo (runtimeDependencies + libs.bundle("test"))
        MavenRepoTask::resolution setTo MavenResolution.TRANSITIVE
    }

    register("docs", ZipTask::class) {
        val docs = file("docs")
        val files = docs.walkTopDown().filter { it.isFile }.sortedBy { it.path }.map {
            Product.newProduct(it, "docs/" + it.relativeTo(docs).invariantSeparatorsPath).fingerprint()
        }.toList()
        val rootFiles = listOf("README.md", "LICENSE").map { Product.newProduct(file(it)).fingerprint() }
        "from" setTo (files + rootFiles)
        "name" setTo "yabuild-docs"
    }
    register("test", EmptyTask::class) {
        depends("//extensions:test", "//tests:test")
    }
    val jars = listOf("//extensions:jar", "//groovy-dsl:jar", "//kotlin-dsl:jar", "//core:jar")
    fatJar("fatJar") {
        val runtime = jars + "//:runtime-deps"
        depends(runtime)
        moduleJars = runtime
        jarName = "yabuild.jar"
        mainClass = "com.github.kostyasha.yabuild.commands.CLI"
    }
    register("dist", SyncTask::class) {
        depends("test")
        "from" setTo (jars + listOf("docs", "fatJar")).map { task(it) }
        "to" setTo dir("target/yabuild/dist")
    }
}
