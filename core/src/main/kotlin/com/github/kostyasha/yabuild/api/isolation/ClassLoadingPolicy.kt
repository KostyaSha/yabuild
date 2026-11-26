package com.github.kostyasha.yabuild.api.isolation

import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.dsl.ScriptBytecode
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.net.URL
import java.net.URLClassLoader
import java.util.Collections

/** A policy may reuse a loader or open a private one for each registration.
 * Change the id when the policy changes in a way that should invalidate task state.
 */
interface ClassLoadingPolicy {
    val id: String
    fun loader(request: ClassLoadingRequest): ClassLoader
}

enum class IsolationMode : ClassLoadingPolicy {
    NONE, CLASSLOADER;

    override val id: String get() = name
    override fun loader(request: ClassLoadingRequest): ClassLoader = when (this) {
        NONE -> request.sharedLoader()
        CLASSLOADER -> request.isolatedLoader()
    }
}

class ClassLoadingRequest internal constructor(
    val project: Project,
    val module: Module?,
    val implementationName: String,
    val parent: ClassLoader,
    val classpath: List<URL>,
    private val additionalUrls: List<URL>,
    private val sharedTypes: Set<String>,
    private val inMemory: Boolean
) {
    /** Existing class definitions remain shared. Built artifacts are visible within their module. */
    fun sharedLoader(): ClassLoader {
        if (additionalUrls.isEmpty()) return parent
        val realm = requireNotNull(module).realm
        // A task spec can construct a declared contract from the producer JAR during configuration.
        // Publish the same contract definition when the task chooses the shared module realm.
        if (parent !== realm) {
            for (name in sharedTypes) realm.importFrom(parent, name)
        }
        additionalUrls.forEach(realm::addURL)
        return realm
    }

    /** Project.close() releases loaders created here. */
    @JvmOverloads
    fun isolatedLoader(privateClasspath: List<URL> = classpath): ClassLoader {
        val loader = ImplementationLoader(privateClasspath, parent, project.scriptBytecode, sharedTypes, inMemory)
        try {
            val type = loader.loadClass(implementationName)
            if (type.classLoader !== loader) {
                throw YABuildException("Cannot isolate $implementationName. Supply its bytecode on the private classpath.")
            }
            return project.ownLoader(loader)
        } catch (e: Throwable) {
            loader.close()
            throw e
        }
    }
}

/** Load local classes and resources first, keeping engine contracts and language runtimes shared. */
private class ImplementationLoader(
    urls: List<URL>, parent: ClassLoader, private val scripts: ScriptBytecode,
    private val sharedTypes: Set<String>, private val inMemory: Boolean
) : URLClassLoader(urls.toTypedArray(), parent) {

    override fun loadClass(name: String, resolve: Boolean): Class<*> = synchronized(getClassLoadingLock(name)) {
        val type = findLoadedClass(name) ?: if (isShared(name)) {
            parent.loadClass(name)
        } else {
            try {
                findClass(name)
            } catch (_: ClassNotFoundException) {
                parent.loadClass(name)
            }
        }
        if (resolve) resolveClass(type)
        type
    }

    override fun findClass(name: String): Class<*> {
        val bytes = scripts.classBytes(parent, name) ?: generatedBytes(name)
        return if (bytes == null) super.findClass(name) else defineClass(name, bytes, 0, bytes.size)
    }

    // Kotlin script engines can expose generated classes as streams without a classpath root.
    private fun generatedBytes(name: String): ByteArray? {
        if (!inMemory) return null
        val source = try {
            parent.loadClass(name)
        } catch (_: ClassNotFoundException) {
            return null
        }
        if (source?.classLoader !== parent) return null
        return parent.getResourceAsStream(name.replace('.', '/') + ".class")?.use { it.readBytes() }
    }

    override fun getResourceAsStream(name: String): java.io.InputStream? {
        if (name.endsWith(".class")) {
            val compiled = scripts.classBytes(parent, name.removeSuffix(".class").replace('/', '.'))
            if (compiled != null) return compiled.inputStream()
        }
        return super.getResourceAsStream(name)
    }

    override fun getResource(name: String): URL? =
        if (sharedClassResource(name)) parent.getResource(name) else findResource(name) ?: parent.getResource(name)

    override fun getResources(name: String): java.util.Enumeration<URL> =
        if (sharedClassResource(name)) parent.getResources(name)
        else Collections.enumeration((findResources(name).toList() + parent.getResources(name).toList()).distinct())

    private fun sharedClassResource(name: String) =
        name.endsWith(".class") && isShared(name.removeSuffix(".class").replace('/', '.'))

    private fun isShared(name: String) = sharedPrefixes.any(name::startsWith) ||
        sharedTypes.any { name == it || name.startsWith(it + '$') } || name.substringBefore('$') in pluginContracts

    companion object {
        private const val ROOT = "com.github.kostyasha.yabuild."
        private val sharedPrefixes = listOf(
            "java.", "jdk.", "kotlin.", "groovy.", "org.codehaus.groovy.", "org.apache.groovy.",
            "org.slf4j.", "org.codehaus.plexus.classworlds.",
            ROOT + "api.", ROOT + "dsl.", ROOT + "build.", ROOT + "graph.", ROOT + "logging.",
            ROOT + "exceptions."
        )
        private val pluginContracts = setOf(
            ROOT + "plugins.module.ModulePlugin", ROOT + "plugins.module.ModulePluginInstance",
            ROOT + "plugins.module.TasksModulePlugin", ROOT + "plugins.project.ProjectPlugin"
        )
    }
}

internal inline fun <T> withContextLoader(loader: ClassLoader?, action: () -> T): T {
    val thread = Thread.currentThread()
    val previous = thread.contextClassLoader
    if (loader == null || loader === previous) return action()
    thread.contextClassLoader = loader
    try {
        return action()
    } finally {
        thread.contextClassLoader = previous
    }
}
