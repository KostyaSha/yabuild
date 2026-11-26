package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsBuilder
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.SourceScope
import com.github.kostyasha.yabuild.api.module.SourceScopeKind
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.dsl.TaskSpec
import java.io.File

private val conventionalMain = SourceScope(
    "main", SourceScopeKind.MAIN, listOf("src/main/java"), listOf("src/main/kotlin"), listOf("src/main/resources")
)

private fun Module.mainSources(scope: String?): SourceScope =
    if (scope != null) sourceScope(scope) else sourceScopes["main"] ?: conventionalMain

private fun AbstractTask.products(directory: String): ProductsProvider =
    ProductsBuilder.newProductsBuilder(this).includeDir(directory).productsProvider.build()

@Task(JvmCompileSpec::class, sharedTypes = [JvmSourceTask::class])
class JvmCompileTask : JvmSourceTask() {
    @Output
    lateinit var classes: ProductsProvider

    override val isAlwaysRun get() = true

    override fun doBuild() {
        val module = getModule()
        val output = dir("classes").absoluteFile.apply { mkdirs() }
        compileSources(module.dir("").absoluteFile, output, module.mainSources(sourceScope), requireSources = false)
        classes = products("classes")
    }
}

@Task(JvmResourcesSpec::class)
class JvmResourcesTask : AbstractTask() {
    @Input(required = false)
    var sourceScope: String? = null

    @Input(required = false)
    var directories: List<String>? = null

    @Output
    lateinit var resources: ProductsProvider

    override val isAlwaysRun get() = true

    override fun doBuild() {
        val module = getModule()
        val output = dir("resources").apply { mkdirs() }
        (directories ?: module.mainSources(sourceScope).resources)
            .map(module::dir).filter(File::isDirectory).forEach { it.copyRecursively(output, overwrite = true) }
        resources = products("resources")
    }
}

@Task(JvmPackageSpec::class)
class JvmPackageTask : AbstractTask() {
    @Input
    lateinit var classes: ProductsProvider

    @Input
    lateinit var resources: ProductsProvider

    @Input(required = false)
    var jarName: String? = null

    @Output
    lateinit var jar: Product

    override val isAlwaysRun: Boolean
        get() = (getPreviousState()?.output as? Product)?.let { !it.srcFile.isFile || it.isChanged } ?: false

    override fun doBuild() {
        val entries = (classes.get() + resources.get()).associateBy { it.dst }.values.sortedBy { it.dst }
        val moduleName = getModule().getName()?.takeIf { it.isNotBlank() } ?: "main"
        jar = writeJvmJar(entries, file(jarName ?: "$moduleName.jar"), file("default-manifest.mf"))
    }
}

@Task(JvmSigningSpec::class)
class JvmSignJarTask : AbstractTask() {
    @Input
    lateinit var archive: ProductsProvider

    @Input(required = false)
    var keystore: String? = null

    @Input(required = false)
    var alias: String? = null

    @Input(required = false)
    var storePasswordEnv: String = "YABUILD_KEYSTORE_PASSWORD"

    @Input(required = false)
    var keyPasswordEnv: String? = null

    @Input(required = false)
    var javaHome: String = System.getProperty("java.home")

    @Output
    lateinit var signedJar: Product

    override val isAlwaysRun get() = true

    override fun doBuild() {
        val keyStorePath = requireNotNull(keystore) { "Configure java.signJar.keystore before running signJar" }
        val keyAlias = requireNotNull(alias) { "Configure java.signJar.alias before running signJar" }
        val module = getModule()
        val input = archive.get().single().srcFile
        val output = file(input.nameWithoutExtension + "-signed.jar").absoluteFile
        val args = listOf("-keystore", module.file(keyStorePath).absolutePath, "-storepass:env", storePasswordEnv) +
            keyPasswordEnv?.let { listOf("-keypass:env", it) }.orEmpty() +
            listOf("-signedjar", output.path, input.absolutePath, keyAlias)
        runJdkTool(module.dir("").absoluteFile, javaHome, "jarsigner", args)
        signedJar = Product.newProduct(output).fingerprint()
    }
}

@Task(JvmDocsSpec::class, sharedTypes = [JvmSourceTask::class])
class JvmDocsTask : AbstractTask() {
    @Input(required = false)
    var options: List<String> = emptyList()

    @Output
    lateinit var docs: ProductsProvider

    override val isAlwaysRun get() = true

    override fun doBuild() {
        val module = getModule()
        val base = module.dir("").absoluteFile
        val compile = module.getTask("javac") as JvmSourceTask
        val sourceFiles = compile.javaSources(base, module.mainSources(compile.sourceScope))
        val output = dir("javadoc").absoluteFile.apply { mkdirs() }
        if (sourceFiles.isNotEmpty()) {
            val classpath = (listOf(compile.dir("classes").absoluteFile) + compile.libraries(base))
                .joinToString(File.pathSeparator) { it.path }
            runJdkTool(base, compile.javaHome, "javadoc", listOf("-encoding", "UTF-8", "--release", compile.release, "-d", output.path,
                "-classpath", classpath) + options + sourceFiles)
        }
        docs = products("javadoc")
    }
}

class JvmResourcesSpec(task: TaskInstance) : TaskSpec(task) {
    var sourceScope by input(JvmResourcesTask::sourceScope, null)
    var directories by input(JvmResourcesTask::directories, null)
}

class JvmPackageSpec(task: TaskInstance) : TaskSpec(task) {
    var jarName by input(JvmPackageTask::jarName, null)
}

class JvmSigningSpec(task: TaskInstance) : TaskSpec(task) {
    var keystore by input(JvmSignJarTask::keystore, null)
    var alias by input(JvmSignJarTask::alias, null)
    var storePasswordEnv by input(JvmSignJarTask::storePasswordEnv, "YABUILD_KEYSTORE_PASSWORD")
    var keyPasswordEnv by input(JvmSignJarTask::keyPasswordEnv, null)
    var javaHome by input(JvmSignJarTask::javaHome, System.getProperty("java.home"))
}

class JvmDocsSpec(task: TaskInstance) : TaskSpec(task) {
    var options by input(JvmDocsTask::options, emptyList())
}
