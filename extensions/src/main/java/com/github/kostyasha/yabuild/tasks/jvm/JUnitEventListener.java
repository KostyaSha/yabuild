package com.github.kostyasha.yabuild.tasks.jvm;

import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** Loaded by JUnit in the forked test JVM from an isolated listener JAR. */
public final class JUnitEventListener implements TestExecutionListener {
    private final Path file = Path.of(System.getProperty("yabuild.junit.events"));
    private final Map<String, Long> started = new HashMap<>();
    private TestPlan plan;

    @Override
    public synchronized void testPlanExecutionStarted(TestPlan plan) {
        this.plan = plan;
    }

    @Override
    public synchronized void executionStarted(TestIdentifier test) {
        started.put(test.getUniqueId(), System.nanoTime());
        emit("STARTED", test, "", "");
    }

    @Override
    public synchronized void executionSkipped(TestIdentifier test, String reason) {
        emit("STARTED", test, "", "");
        emit("SKIPPED", test, reason, "");
        for (var child : plan.getChildren(test)) {
            executionSkipped(child, reason);
        }
        emit("FINISHED", test, "0", "");
    }

    @Override
    public synchronized void executionFinished(TestIdentifier test, TestExecutionResult result) {
        var error = result.getThrowable().orElse(null);
        if (result.getStatus() == TestExecutionResult.Status.FAILED) {
            var details = new StringWriter();
            if (error != null) error.printStackTrace(new PrintWriter(details));
            emit("FAILED", test, error == null ? "Test failed" : error.toString(), details.toString());
        } else if (result.getStatus() == TestExecutionResult.Status.ABORTED) {
            emit("SKIPPED", test, error == null ? "Test aborted" : error.toString(), "");
        }
        var start = started.remove(test.getUniqueId());
        long elapsed = start == null ? 0 : TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        emit("FINISHED", test, Long.toString(elapsed), "");
    }

    @Override
    public synchronized void reportingEntryPublished(TestIdentifier test, ReportEntry entry) {
        for (String stream : new String[]{"stdout", "stderr"}) {
            String output = entry.getKeyValuePairs().get(stream);
            if (output != null) emit("OUTPUT", test, output, stream);
        }
    }

    private void emit(String kind, TestIdentifier test, String value, String extra) {
        byte[][] fields = Stream.of(kind, test.getUniqueId(), test.getParentId().orElse(""),
                        test.getDisplayName(), Boolean.toString(test.isContainer()), value, extra)
                .map(field -> field.getBytes(StandardCharsets.UTF_8)).toArray(byte[][]::new);
        int size = Arrays.stream(fields).mapToInt(field -> Integer.BYTES + field.length).sum();
        var record = ByteBuffer.allocate(Integer.BYTES + size).putInt(size);
        for (var field : fields) {
            record.putInt(field.length).put(field);
        }
        try {
            Files.write(file, record.array(), StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
