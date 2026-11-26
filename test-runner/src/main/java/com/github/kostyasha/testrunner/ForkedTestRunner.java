package com.github.kostyasha.testrunner;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Runs a framework adapter and delivers structured events and process output to the caller. */
public final class ForkedTestRunner {
    public static final String EVENT_FILE_PROPERTY = "testrunner.events";

    private ForkedTestRunner() {}

    /** The caller supplies an empty event file and a path for combined stdout and stderr. */
    public static int run(List<String> command, Path directory, Path eventFile, Path logFile,
                          Consumer<TestEvent> events, Consumer<String> output)
            throws IOException, InterruptedException {
        var process = new ProcessBuilder(command).directory(directory.toFile())
                .redirectErrorStream(true).redirectOutput(logFile.toFile()).start();
        try (var eventInput = new RandomAccessFile(eventFile.toFile(), "r");
             var logInput = new RandomAccessFile(logFile.toFile(), "r")) {
            process.getOutputStream().close();
            while (!process.waitFor(50, TimeUnit.MILLISECONDS)) {
                TestEventFile.drain(eventInput, events);
                drainLog(logInput, output, false);
            }
            TestEventFile.drain(eventInput, events);
            drainLog(logInput, output, true);
            if (eventInput.getFilePointer() != eventInput.length()) {
                throw new IOException("Truncated test event stream");
            }
            return process.exitValue();
        } finally {
            if (process.isAlive()) process.destroyForcibly().onExit().join();
        }
    }

    private static void drainLog(RandomAccessFile input, Consumer<String> output, boolean finished) throws IOException {
        while (true) {
            long start = input.getFilePointer();
            String line = input.readLine();
            if (line == null) return;
            long end = input.getFilePointer();
            if (!finished && end == input.length()) {
                input.seek(end - 1);
                if (input.read() != '\n') {
                    input.seek(start);
                    return;
                }
            }
            output.accept(new String(line.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8));
        }
    }
}
