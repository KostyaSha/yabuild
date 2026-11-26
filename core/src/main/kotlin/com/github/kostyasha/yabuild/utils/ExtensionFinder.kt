package com.github.kostyasha.yabuild.utils

import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.URL
import java.util.HashSet

/**
 * Like ServiceLoader, but provides only Classes.
 */
object ExtensionFinder {
    private const val PREFIX = "META-INF/yabuild/"

    @JvmStatic
    fun <T> findExtensions(cl: Class<T>): MutableSet<Class<out T>> {
        return findExtensions<T>(cl, Thread.currentThread().getContextClassLoader())
    }

    @JvmStatic
    fun <T> findExtensions(cl: Class<T>, classLoader: ClassLoader): MutableSet<Class<out T>> {
        val classes = HashSet<Class<out T>>()
        val fullName = PREFIX + cl.getName()
        try {
            val configs = classLoader.getResources(fullName)
            while (configs.hasMoreElements()) {
                val url = configs.nextElement()
                for (clName in parse(url)) {
                    // The task registry also supplies Groovy DSL imports such as IsolationMode.
                    @Suppress("UNCHECKED_CAST")
                    val type = classLoader.loadClass(clName) as Class<out T>
                    classes.add(type)
                }
            }
        } catch (e: IOException) {
            throw RuntimeException(e)
        } catch (e: ClassNotFoundException) {
            throw RuntimeException(e)
        }
        return classes
    }

    @Throws(IOException::class)
    @JvmStatic
    fun parse(url: URL): MutableSet<String> {
        val strings: MutableSet<String> = HashSet()
        BufferedReader(InputStreamReader(url.openStream())).use { br ->
            var line: String?
            while ((br.readLine().also { line = it }) != null) {
                if (!line!!.isEmpty() && !line.startsWith("#")) {
                    strings.add(line)
                }
            }
        }
        return strings
    }
}
