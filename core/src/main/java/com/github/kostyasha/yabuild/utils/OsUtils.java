package com.github.kostyasha.yabuild.utils;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.util.List;

import static org.codehaus.groovy.runtime.InvokerHelper.asList;

public class OsUtils {

    private OsUtils() {
    }

    /**
     * @param directory context path for running command.
     */
    public static void execCmdQuiet(File directory, List<String> cmd) throws IOException, InterruptedException {
        ProcessBuilder processBuilder = new ProcessBuilder();
        processBuilder.directory(directory);

        processBuilder.redirectError(ProcessBuilder.Redirect.DISCARD) // require java9
                .redirectOutput(ProcessBuilder.Redirect.DISCARD);

        processBuilder.command(cmd);

        Process proc = processBuilder.start();

        int exitCode = proc.waitFor();
        if (exitCode != 0) {
            throw new IOException("Command exit code: " + exitCode);
        }
    }

    public static String execCmd(File directory, String... cmd) throws IOException, InterruptedException {
        return execCmd(directory, asList(cmd));
    }

    /**
     * @param directory context path for running command.
     */
    public static String execCmd(File directory, List<String> cmd) throws IOException, InterruptedException {
        return execCmd(directory, cmd, null);
    }

    public static String execCmd(File directory, List<String> cmd, PrintStream printStream) throws IOException, InterruptedException {
        ProcessBuilder processBuilder = new ProcessBuilder();
        processBuilder.directory(directory);

//        processBuilder.redirectErrorStream(true);
        processBuilder.redirectError(ProcessBuilder.Redirect.INHERIT)
                .redirectOutput(ProcessBuilder.Redirect.INHERIT);
        processBuilder.command(cmd);

        Process proc = processBuilder.start();

        try (InputStreamReader isr = new InputStreamReader(proc.getInputStream());
             BufferedReader stdInput = new BufferedReader(isr)) {
            if (printStream != null) {
                printStream.println(stdInput.readLine());
            }
        }

        int exitCode = proc.waitFor();
        if (exitCode != 0) {
            throw new IOException("Command exit code: " + exitCode);
        }

        return "";
    }
}
