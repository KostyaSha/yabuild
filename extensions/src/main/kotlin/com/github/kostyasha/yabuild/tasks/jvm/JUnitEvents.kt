package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.logging.BuildEvent.Test
import com.github.kostyasha.yabuild.logging.BuildEvent.Test.Kind
import com.github.kostyasha.yabuild.logging.BuildLogger
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream

internal class JUnitEvents(private val task: String, private val logger: BuildLogger) {
    fun run(base: File, javaHome: String, classpath: String, arguments: List<String>) {
        val directory = Files.createTempDirectory("yabuild-junit").toFile()
        try {
            val listener = directory.toPath().resolve("listener.jar")
            writeListenerJar(listener)
            val events = Files.createFile(directory.toPath().resolve("events"))
            val command = jdkCommand(base, javaHome, "java", listOf(
                "-ea", "-Dyabuild.junit.events=$events", "-cp", classpath + File.pathSeparator + listener
            ) + arguments + listOf(
                "--config=junit.platform.output.capture.stdout=true",
                "--config=junit.platform.output.capture.stderr=true"
            ))
            logger.emit(Test(task, Kind.RUN_STARTED))
            var error: String? = null
            try {
                val process = ProcessBuilder(command).directory(base).inheritIO().start()
                val exit = try {
                    RandomAccessFile(events.toFile(), "r").use { input ->
                        while (!process.waitFor(50, TimeUnit.MILLISECONDS)) drain(input)
                        drain(input)
                        if (input.filePointer != input.length()) throw IOException("Truncated JUnit event stream")
                    }
                    process.exitValue()
                } finally {
                    if (process.isAlive) process.destroyForcibly()
                }
                if (exit != 0) throw IOException("Command exit code: $exit")
            } catch (e: IOException) {
                error = e.message
                throw e
            } finally {
                logger.emit(Test(task, Kind.RUN_FINISHED, text = error))
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun drain(input: RandomAccessFile) {
        while (input.length() - input.filePointer >= Int.SIZE_BYTES) {
            val start = input.filePointer
            val size = input.readInt()
            if (size < 7 * Int.SIZE_BYTES) throw IOException("Invalid JUnit event size: $size")
            // The child can still be writing the record when we reach EOF.
            if (input.length() - input.filePointer < size) {
                input.seek(start)
                return
            }
            val record = ByteBuffer.wrap(ByteArray(size).also { input.readFully(it) })
            val kind = Kind.valueOf(record.readField())
            val id = record.readField()
            val parent = record.readField().ifEmpty { null }
            val name = record.readField()
            val suite = record.readField().toBoolean()
            val value = record.readField()
            val extra = record.readField()
            logger.emit(Test(
                task, kind, id, parent, name, suite,
                durationMillis = value.takeIf { kind == Kind.FINISHED }?.toLong(),
                text = value.takeIf { kind == Kind.OUTPUT || kind == Kind.FAILED || kind == Kind.SKIPPED },
                details = extra.takeIf { kind == Kind.FAILED },
                stderr = kind == Kind.OUTPUT && extra == "stderr"
            ))
        }
    }

    private fun ByteBuffer.readField(): String {
        if (remaining() < Int.SIZE_BYTES) throw IOException("Incomplete JUnit event field")
        val size = int
        if (size < 0 || size > remaining()) throw IOException("Invalid JUnit event field size: $size")
        return ByteArray(size).also { get(it) }.toString(Charsets.UTF_8)
    }

    private fun writeListenerJar(path: Path) {
        JarOutputStream(Files.newOutputStream(path)).use { jar ->
            val resource = LISTENER.replace('.', '/') + ".class"
            jar.putNextEntry(JarEntry(resource))
            requireNotNull(javaClass.classLoader.getResourceAsStream(resource)).use { it.copyTo(jar) }
            jar.closeEntry()
            jar.putNextEntry(JarEntry("META-INF/services/org.junit.platform.launcher.TestExecutionListener"))
            jar.write("$LISTENER\n".toByteArray(Charsets.UTF_8))
            jar.closeEntry()
        }
    }

    private companion object {
        const val LISTENER = "com.github.kostyasha.yabuild.tasks.jvm.JUnitEventListener"
    }
}
