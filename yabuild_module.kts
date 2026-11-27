import com.github.kostyasha.yabuild.dsl.DependencyCatalog
import com.github.kostyasha.yabuild.tasks.maven.MavenResolution
import com.github.kostyasha.yabuild.tasks.maven.mavenRepo
import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.TaskResult
import com.github.kostyasha.yabuild.api.TaskState
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.tasks.EmptyTask
import com.github.kostyasha.yabuild.tasks.jvm.binaryDistribution
import com.github.kostyasha.yabuild.tasks.jvm.fatJar
import com.github.kostyasha.yabuild.tasks.zip
import com.github.kostyasha.yabuild.tasks.java.sync
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import org.apache.commons.io.FileUtils

@Task(version = 1)
class CleanProjectCaches : AbstractTask() {
    override val isAlwaysRun get() = true

    // Cleaning includes this task's directory, so run without opening or creating a task state.
    override fun getPreviousState(): TaskState? = null
    override fun deleteState() = Unit
    override fun saveState() = Unit

    override fun run() {
        doBuild()
        setResult(TaskResult.SUCCESS)
    }

    override fun doBuild() {
        val project = getModule().project
        val root = project.projectDir.toPath().toRealPath()
        val directories = project.moduleRegistry.allModules.values
            .mapNotNull { it.moduleDir?.toPath()?.toRealPath() }
            .plus(root).distinct().filter { it.startsWith(root) }.sorted()
        for (directory in directories) {
            val cache = directory.resolve(Project.MODULE_TMPDIR)
            if (!Files.exists(cache, NOFOLLOW_LINKS)) continue
            FileUtils.forceDelete(cache.toFile())
            logln("Cleared ", root.relativize(cache).toString())
        }
    }
}

val libs = plugins.named("libs", DependencyCatalog::class.java)

tasks {
    register("clean", CleanProjectCaches::class)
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
        from = listOf(task("docs"), task("binZip"))
        to = dir("target/yabuild/dist")
    }
}
