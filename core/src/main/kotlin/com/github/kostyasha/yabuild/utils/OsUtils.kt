package com.github.kostyasha.yabuild.utils

import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.PrintStream

object OsUtils {
    /**
     * @param directory context path for running command.
     */
    @Throws(IOException::class, InterruptedException::class)
    @JvmStatic
    fun execCmdQuiet(directory: File?, cmd: MutableList<String>) {
        val processBuilder = ProcessBuilder()
        processBuilder.directory(directory)

        processBuilder.redirectError(ProcessBuilder.Redirect.DISCARD) // require java9
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)

        processBuilder.command(cmd)

        val proc = processBuilder.start()

        val exitCode = proc.waitFor()
        if (exitCode != 0) {
            throw IOException("Command exit code: " + exitCode)
        }
    }

    @Throws(IOException::class, InterruptedException::class)
    @JvmStatic
    fun execCmd(directory: File?, vararg cmd: String): String {
        return execCmd(directory, cmd.toMutableList())
    }

    /**
     * @param directory context path for running command.
     */
    @JvmOverloads
    @Throws(IOException::class, InterruptedException::class)
    @JvmStatic
    fun execCmd(directory: File?, cmd: MutableList<String>, printStream: PrintStream? = null): String {
        val processBuilder = ProcessBuilder()
        processBuilder.directory(directory)

        //        processBuilder.redirectErrorStream(true);
        processBuilder.redirectError(ProcessBuilder.Redirect.INHERIT)
            .redirectOutput(ProcessBuilder.Redirect.INHERIT)
        processBuilder.command(cmd)

        val proc = processBuilder.start()

        InputStreamReader(proc.getInputStream()).use { isr ->
            BufferedReader(isr).use { stdInput ->
                if (printStream != null) {
                    printStream.println(stdInput.readLine())
                }
            }
        }
        val exitCode = proc.waitFor()
        if (exitCode != 0) {
            throw IOException("Command exit code: " + exitCode)
        }

        return ""
    }
}
