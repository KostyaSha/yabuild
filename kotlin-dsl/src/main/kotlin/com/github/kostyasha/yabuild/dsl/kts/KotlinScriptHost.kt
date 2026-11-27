package com.github.kostyasha.yabuild.dsl.kts

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitOption.FOLLOW_LINKS
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.concurrent.ConcurrentHashMap
import kotlin.script.experimental.api.CompiledScript
import kotlin.script.experimental.api.ResultValue
import kotlin.script.experimental.api.ScriptCompilationConfiguration
import kotlin.script.experimental.api.ScriptDiagnostic
import kotlin.script.experimental.api.ScriptEvaluationConfiguration
import kotlin.script.experimental.api.SourceCode
import kotlin.script.experimental.api.compilerOptions
import kotlin.script.experimental.api.dependencies
import kotlin.script.experimental.api.implicitReceivers
import kotlin.script.experimental.api.valueOr
import kotlin.script.experimental.host.FileScriptSource
import kotlin.script.experimental.host.ScriptingHostConfiguration
import kotlin.script.experimental.jvm.CompiledJvmScriptsCache
import kotlin.script.experimental.jvm.JvmDependency
import kotlin.script.experimental.jvm.baseClassLoader
import kotlin.script.experimental.jvm.compilationCache
import kotlin.script.experimental.jvm.defaultJvmScriptingHostConfiguration
import kotlin.script.experimental.jvm.dependenciesFromClassloader
import kotlin.script.experimental.jvm.jvm
import kotlin.script.experimental.jvmhost.BasicJvmScriptingHost
import kotlin.script.experimental.jvmhost.CompiledScriptJarsCache
import org.apache.commons.codec.digest.DigestUtils
import org.jetbrains.kotlin.config.KotlinCompilerVersion
import org.slf4j.LoggerFactory

internal class KotlinScriptHost {
    // The configuration provider is scoped to one project load. Its classpath is shared by parallel modules.
    private val classpathDigests = ConcurrentHashMap<Path, String>()

    fun evaluate(file: File, project: Project, module: ModuleDsl? = null) {
        val classLoader = Thread.currentThread().contextClassLoader ?: YabuildDsl::class.java.classLoader
        val compilation = ScriptCompilationConfiguration {
            if (module != null) implicitReceivers(ModuleDsl::class)
            jvm { dependenciesFromClassloader(classLoader = classLoader, wholeClasspath = true, unpackJarCollections = true) }
        }
        val evaluation = ScriptEvaluationConfiguration {
            if (module != null) implicitReceivers(module)
            jvm { baseClassLoader(classLoader) }
        }
        val script = FileScriptSource(file.absoluteFile.normalize())
        val cacheDirectory = project.file(Project.CONFIG_DIR_HOME).toPath().toAbsolutePath().normalize()
            .resolve("kotlin-scripts")
        val cacheFile = cacheAccess("fingerprint", cacheDirectory) {
            cacheFile(cacheDirectory, script, compilation, module != null)
        }
        // Keep each evaluation independent, including executions that load `include` scripts recursively.
        val host = if (cacheFile == null) BasicJvmScriptingHost() else {
            BasicJvmScriptingHost(ScriptingHostConfiguration(defaultJvmScriptingHostConfiguration) {
                jvm { compilationCache(ScriptJarCache(cacheFile)) }
            })
        }
        val result = host.eval(script, compilation, evaluation).valueOr { failure ->
            val errors = failure.reports.filter { it.severity >= ScriptDiagnostic.Severity.ERROR }
            throw YABuildException(errors.joinToString("\n") { it.render() }, errors.firstNotNullOfOrNull { it.exception })
        }
        val value = result.returnValue
        if (value is ResultValue.Error) throw value.error
    }

    private fun cacheFile(
        directory: Path, script: FileScriptSource, compilation: ScriptCompilationConfiguration, module: Boolean
    ): Path? {
        val classpath = compilation[ScriptCompilationConfiguration.dependencies].orEmpty().flatMap { dependency ->
            if (dependency !is JvmDependency) return null
            dependency.classpath.map { it.toPath().toAbsolutePath().normalize() }
        }
        // A classpath rooted above the cache would include our own JARs in its fingerprint.
        if (classpath.any(directory::startsWith)) return null
        val options = compilation[ScriptCompilationConfiguration.compilerOptions].orEmpty()
        val key = buildList {
            add("yabuild-kotlin-script-v1")
            add(KotlinCompilerVersion.VERSION)
            add(System.getProperty("java.home"))
            add(System.getProperty("java.runtime.version"))
            add(if (module) ModuleDsl::class.java.name else "project")
            add(options.size.toString())
            addAll(options)
            add(classpath.size.toString())
            for (entry in classpath) {
                add(entry.toString())
                add(classpathDigests.computeIfAbsent(entry, ::classpathDigest))
            }
            add(script.file.path)
            add(script.text)
        }.joinToString("\u0000")
        return directory.resolve(DigestUtils.sha256Hex(key) + ".jar")
    }

    private fun classpathDigest(path: Path): String = when {
        Files.notExists(path) -> "missing"
        Files.isRegularFile(path) -> fileDigest(path)
        Files.isDirectory(path) -> Files.walk(path, FOLLOW_LINKS).use { files ->
            val hash = DigestUtils.getSha256Digest()
            files.filter { Files.isRegularFile(it) }.sorted().forEach { file ->
                hash.update(path.relativize(file).toString().toByteArray(Charsets.UTF_8))
                hash.update(0)
                hash.update(fileDigest(file).toByteArray(Charsets.US_ASCII))
                hash.update(0)
            }
            java.util.HexFormat.of().formatHex(hash.digest())
        }
        else -> throw IOException("Unsupported script classpath entry: $path")
    }

    private fun fileDigest(file: Path): String = Files.newInputStream(file).use(DigestUtils::sha256Hex)
}

private class ScriptJarCache(private val file: Path) : CompiledJvmScriptsCache {
    override fun get(script: SourceCode, scriptCompilationConfiguration: ScriptCompilationConfiguration): CompiledScript? =
        cacheAccess("read", file) {
            CompiledScriptJarsCache { _, _ -> file.toFile() }.get(script, scriptCompilationConfiguration)
        }

    override fun store(
        compiledScript: CompiledScript, script: SourceCode, scriptCompilationConfiguration: ScriptCompilationConfiguration
    ) {
        cacheAccess("write", file) {
            Files.createDirectories(file.parent)
            val pending = Files.createTempFile(file.parent, "script-", ".jar")
            try {
                CompiledScriptJarsCache { _, _ -> pending.toFile() }.store(compiledScript, script, scriptCompilationConfiguration)
                Files.move(pending, file, ATOMIC_MOVE, REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(pending)
            }
        }
    }
}

private val cacheLog = LoggerFactory.getLogger(KotlinScriptHost::class.java)

private inline fun <T> cacheAccess(operation: String, path: Path, action: () -> T): T? =
    try {
        action()
    } catch (failure: Exception) {
        cacheLog.debug("Could not {} Kotlin script cache at {}", operation, path, failure)
        null
    }
