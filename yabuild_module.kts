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
    val dependencySets = mapOf(
        "runtime" to runtimeDependencies,
        "test" to (runtimeDependencies + libs.bundle("test"))
    )
    for ((name, coordinates) in dependencySets) {
        val lockFile = "$name-deps.lock"
        register("$name-deps", MavenRepoTask::class) {
            MavenRepoTask::artifacts setTo coordinates
            MavenRepoTask::resolution setTo MavenResolution.LOCKED
            MavenRepoTask::lockFile setTo lockFile
        }
        register("update-$name-deps-lock", MavenRepoTask::class) {
            MavenRepoTask::artifacts setTo coordinates
            MavenRepoTask::resolution setTo MavenResolution.TRANSITIVE
            MavenRepoTask::lockFile setTo lockFile
        }
    }
    register("update-dependency-locks", EmptyTask::class) {
        depends(dependencySets.keys.map { "update-$it-deps-lock" })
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
    val jars = listOf("//extensions:jar", "//groovy-dsl:jar", "//kotlin-dsl:jar", "//core:jar", "//test-runner:jar")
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
