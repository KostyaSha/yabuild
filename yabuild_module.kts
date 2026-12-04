import com.github.kostyasha.yabuild.dsl.DependencyCatalog
import com.github.kostyasha.yabuild.tasks.maven.MavenResolution
import com.github.kostyasha.yabuild.tasks.maven.mavenRepo
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.tasks.EmptyTask
import com.github.kostyasha.yabuild.tasks.jvm.binaryDistribution
import com.github.kostyasha.yabuild.tasks.jvm.fatJar
import com.github.kostyasha.yabuild.tasks.zip
import com.github.kostyasha.yabuild.tasks.java.sync

val libs = plugins.named("libs", DependencyCatalog::class.java)

tasks {
    val runtimeDependencies = listOf("extensions", "core", "groovy", "kotlin").flatMap { libs.bundle(it) }
    val dependencySets = mapOf(
        "runtime" to runtimeDependencies,
        "test" to (runtimeDependencies + libs.bundle("test"))
    )
    for ((name, coordinates) in dependencySets) {
        val lockPath = "$name-deps.lock"
        mavenRepo("$name-deps") {
            artifacts = coordinates
            resolution = MavenResolution.LOCKED
            lockFile = lockPath
        }
        mavenRepo("update-$name-deps-lock") {
            artifacts = coordinates
            resolution = MavenResolution.TRANSITIVE
            lockFile = lockPath
        }
    }
    register("update-dependency-locks", EmptyTask::class) {
        depends(dependencySets.keys.map { "update-$it-deps-lock" })
    }

    zip("sources") {
        val modules = listOf("core", "extensions", "groovy-dsl", "kotlin-dsl", "test-runner")
        val roots = modules.flatMap { module -> listOf(file("$module/src/main/java"), file("$module/src/main/kotlin")) }
        from = roots.flatMap { root ->
            root.walkTopDown().filter { it.isFile && it.extension in listOf("java", "kt") }.sortedBy { it.path }.map {
                Product.newProduct(it, it.relativeTo(root).invariantSeparatorsPath)
            }.toList()
        }
        name = "yabuild-${file("VERSION").readText().trim()}-sources"
    }
    zip("docs") {
        val docs = file("docs")
        val files = docs.walkTopDown().filter { it.isFile }.sortedBy { it.path }.map {
            Product.newProduct(it, "docs/" + it.relativeTo(docs).invariantSeparatorsPath)
        }.toList()
        val rootFiles = listOf("README.md", "LICENSE").map { Product.newProduct(file(it)) }
        from = files + rootFiles
        name = "yabuild-docs"
    }
    register("test", EmptyTask::class) {
        depends("//extensions:test", "//tests:test")
    }
    val jars = listOf("//extensions:jar", "//groovy-dsl:jar", "//kotlin-dsl:jar", "//core:jar", "//test-runner:jar")
    val runtime = jars + "//:runtime-deps"
    fatJar("fatJar") {
        depends(runtime)
        moduleJars = runtime
        jarName = "yabuild.jar"
        mainClass = "com.github.kostyasha.yabuild.commands.CLI"
    }
    sync("cli") {
        from = listOf(task("fatJar"))
        to = dir("target/yabuild/cli")
    }
    binaryDistribution("binZip") {
        depends(runtime)
        libraries = runtime.map { task(it) }
        val versionFile = file("VERSION")
        version = versionFile.readText().trim()
        from = listOf(
            Product.newProduct(versionFile),
            Product.newProduct(file("src/dist/bin/yabuild"), "bin/yabuild"),
            Product.newProduct(file("src/dist/bin/yabuild.cmd"), "bin/yabuild.cmd"),
            Product.newProduct(file("LICENSE")),
            Product.newProduct(file("README.md"))
        )
    }
    sync("dist") {
        depends("test")
        from = listOf(task("docs"), task("sources"), task("binZip"))
        to = dir("target/yabuild/dist")
    }
}
