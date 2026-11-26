package com.github.kostyasha.yabuild.build

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.TaskVersionStrategy
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.build.ImplementationClasses.ClassFiles
import com.github.kostyasha.yabuild.build.ImplementationClasses.Fingerprint
import com.github.kostyasha.yabuild.dsl.ScriptActions
import com.github.kostyasha.yabuild.dsl.ScriptBytecode
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.dsl.TaskSpec
import java.io.IOException
import java.net.JarURLConnection
import java.net.URI
import java.net.URL
import java.nio.file.Path
import java.util.ArrayDeque
import java.util.HashMap
import java.util.HashSet
import java.util.Optional
import java.util.TreeMap
import java.util.jar.JarFile
import org.apache.commons.codec.digest.DigestUtils
import org.apache.commons.lang3.reflect.FieldUtils
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.commons.ClassRemapper
import org.objectweb.asm.commons.Remapper

/** Task implementation bytecode and its symbolic class references, scoped to a loaded project.  */
open class ImplementationClasses : TaskVersionStrategy {
    private data class Fingerprint(val checksum: String, val references: Set<String>)

    private val closures: MutableMap<Class<*>, MutableMap<String, String>> =
        HashMap<Class<*>, MutableMap<String, String>>()
    private val resolved: MutableMap<ClassLoader, MutableMap<String, Optional<Fingerprint>>> =
        HashMap<ClassLoader, MutableMap<String, Optional<Fingerprint>>>()
    private val resources: MutableMap<String, Fingerprint> = HashMap()

    /** Override to reuse the class traversal and choose a different digest.  */
    protected open fun checksum(bytecode: ByteArray?): String {
        return DigestUtils.sha256Hex(bytecode)
    }

    override fun inputLabel(): String {
        return "Implementation class"
    }

    @Throws(IOException::class)
    override fun snapshot(task: AbstractTask): MutableMap<String, String> {
        val scripts = task.getModule().project.scriptBytecode
        val implementation = closure(task.javaClass, scripts)
        var result: MutableMap<String, String>? = null
        for (field in FieldUtils.getFieldsListWithAnnotation(task.javaClass, Input::class.java)) {
            val value: Any?
            try {
                value = FieldUtils.readField(field, task, true)
            } catch (e: IllegalAccessException) {
                throw IOException("Cannot inspect task input " + field.getName(), e)
            }
            if (ScriptActions.supports(value)) {
                if (result == null) result = TreeMap<String, String>(implementation)
                for (entry in closure(value!!.javaClass, scripts).entries) {
                    result.put(field.getName() + " -> " + entry.key, entry.value)
                }
            }
        }
        return if (result == null) implementation else result
    }

    @Synchronized
    @Throws(IOException::class)
    private fun closure(root: Class<*>, scripts: ScriptBytecode): MutableMap<String, String> {
        var cached = closures.get(root)
        if (cached != null) return cached

        val result: MutableMap<String, String> = TreeMap()
        val pending = ArrayDeque<String>()
        val visited: MutableSet<String> = HashSet()
        pending.add(root.getName())
        ClassFiles().use { files ->
            while (!pending.isEmpty()) {
                val name = pending.removeFirst()
                if (!visited.add(name)) continue
                val entry = lookup(root.getClassLoader(), name, files, scripts)
                if (entry == null) {
                    if (name == root.getName()) {
                        throw IOException("Cannot read implementation bytecode for " + name)
                    }
                    continue  // Platform classes and optional types absent from this loader.
                }
                result.put(name, entry.checksum)
                pending.addAll(entry.references!!)
            }
        }
        cached = java.util.Map.copyOf<String, String>(result)
        closures.put(root, cached)
        return cached
    }

    @Throws(IOException::class)
    private fun lookup(loader: ClassLoader, name: String, files: ClassFiles, scripts: ScriptBytecode): Fingerprint? {
        val index =
            resolved.computeIfAbsent(loader) { unused: ClassLoader? -> HashMap<String, Optional<Fingerprint>>() }
        val known = index.get(name)
        if (known != null) return known.orElse(null)

        var entry: Fingerprint? = null
        var current: ClassLoader? = loader
        while (current != null) {
            val compiled = scripts.classBytes(current, name)
            if (compiled != null) {
                val ownerIndex =
                    resolved.computeIfAbsent(current) { unused: ClassLoader? -> HashMap<String, Optional<Fingerprint>>() }
                entry = ownerIndex.computeIfAbsent(name) { unused: kotlin.String? ->
                    java.util.Optional.of<Fingerprint>(
                        inspect(
                            compiled,
                            true
                        )
                    )
                }!!.orElseThrow()
                break
            }
            current = current.getParent()
        }
        if (entry == null) {
            val url = loader.getResource(name.replace('.', '/') + ".class")
            if (url != null && url.getProtocol() != "jrt") {
                val key = url.toExternalForm()
                entry = resources.get(key)
                if (entry == null) {
                    val bytes = files.read(url)
                    entry = if (runtimeBoundary(name))
                        Fingerprint(checksum(bytes), mutableSetOf<String>())
                    else
                        inspect(bytes, false)
                    resources.put(key, entry)
                }
            }
        }
        index.put(name, Optional.ofNullable<Fingerprint>(entry))
        return entry
    }

    // Reuse each archive for this traversal, without the JVM-wide JarURLConnection cache.
    // A later project with a fresh loader can replace a plugin JAR at the same path.
    private class ClassFiles : AutoCloseable {
        private val archives: MutableMap<String, JarFile> = HashMap()

        @Throws(IOException::class)
        fun read(url: URL): ByteArray {
            val connection = url.openConnection()
            connection.setUseCaches(false)
            if (connection is JarURLConnection && connection.getJarFileURL().getProtocol() == "file") {
                val location = connection.getJarFileURL().toExternalForm()
                var archive = archives.get(location)
                if (archive == null) {
                    archive = JarFile(Path.of(URI.create(location)).toFile(), false)
                    archives.put(location, archive)
                }
                archive.getInputStream(archive.getJarEntry(connection.getEntryName())).use { `in` ->
                    return `in`.readAllBytes()
                }
            }
            connection.getInputStream().use { `in` ->
                return `in`.readAllBytes()
            }
        }

        @Throws(IOException::class)
        override fun close() {
            for (archive in archives.values) archive.close()
        }
    }

    // External .class files are hashed verbatim. For in-memory DSL classes, discard debug
    // locations so moving an unrelated task's declaration in the script doesn't invalidate it.
    private fun inspect(bytecode: ByteArray, fromScript: Boolean): Fingerprint {
        val references: MutableSet<String> = HashSet()
        val target = ClassWriter(0)
        val collector: Remapper = object : Remapper() {
            override fun map(internalName: String): String {
                references.add(internalName.replace('/', '.'))
                return internalName
            }
        }
        val visitor: ClassRemapper = object : ClassRemapper(target, collector) {
            // Nest membership is bookkeeping, not a reference from this class to each sibling.
            override fun visitInnerClass(name: String, outer: String?, inner: String?, access: Int) {
                target.visitInnerClass(name, outer, inner, access)
            }

            override fun visitNestHost(host: String) {
                target.visitNestHost(host)
            }

            override fun visitNestMember(member: String) {
                target.visitNestMember(member)
            }

            override fun visitOuterClass(owner: String, name: String?, descriptor: String?) {
                target.visitOuterClass(owner, name, descriptor)
            }
        }
        ClassReader(bytecode).accept(visitor, ClassReader.SKIP_DEBUG)
        return Fingerprint(checksum(if (fromScript) target.toByteArray() else bytecode), references)
    }

    companion object {
        // These types bridge ordinary task code to the entire build engine or Groovy compiler.
        // Keep their own fingerprints, but stop the implementation traversal at this boundary.
        private fun runtimeBoundary(name: String): Boolean {
            return name == AbstractTask::class.java.getName() || name == Project::class.java.getName()
                    || name == Module::class.java.getName() || name == TaskInstance::class.java.getName()
                    || name == Task::class.java.getName() || name == TaskSpec::class.java.getName()
                    || name == ImplementationClasses::class.java.getName()
                    || name.startsWith("kotlin.") || name.startsWith("groovy.") || name.startsWith("org.codehaus.groovy.")
                    || name.startsWith("org.apache.groovy.")
        }
    }
}
