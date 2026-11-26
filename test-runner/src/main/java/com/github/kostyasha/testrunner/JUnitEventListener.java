package com.github.kostyasha.testrunner;

import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Publishes JUnit Platform events in the runner protocol. */
final class JUnitEventListener implements TestExecutionListener {
    private static final int CHUNK_SIZE = 8192;
    private final Path file;
    private final InheritableThreadLocal<Scope> current = new InheritableThreadLocal<>();
    private final Map<String, Scope> active = new HashMap<>();
    private TestPlan plan;

    JUnitEventListener(Path file) {
        this.file = file;
    }

    void captureOutput() {
        System.setOut(new PrintStream(new CaptureStream(System.out, false), true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(new CaptureStream(System.err, true), true, StandardCharsets.UTF_8));
    }

    @Override
    public synchronized void testPlanExecutionStarted(TestPlan plan) {
        this.plan = plan;
    }

    @Override
    public synchronized void executionStarted(TestIdentifier test) {
        emit("STARTED", test, "", "");
        var scope = new Scope(test, current.get());
        active.put(test.getUniqueId(), scope);
        current.set(scope);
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
        var scope = active.remove(test.getUniqueId());
        if (scope != null) {
            scope.open = false;
            flush(scope, false);
            flush(scope, true);
            if (current.get() == scope) {
                if (scope.previous == null) current.remove();
                else current.set(scope.previous);
            }
        }
        var error = result.getThrowable().orElse(null);
        if (result.getStatus() == TestExecutionResult.Status.FAILED) {
            var details = new StringWriter();
            if (error != null) error.printStackTrace(new PrintWriter(details));
            emit("FAILED", test, error == null ? "Test failed" : error.toString(), details.toString());
        } else if (result.getStatus() == TestExecutionResult.Status.ABORTED) {
            emit("SKIPPED", test, error == null ? "Test aborted" : error.toString(), "");
        }
        long elapsed = scope == null ? 0 : TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - scope.started);
        emit("FINISHED", test, Long.toString(elapsed), "");
    }

    @Override
    public synchronized void reportingEntryPublished(TestIdentifier test, ReportEntry entry) {
        for (String stream : new String[]{"stdout", "stderr"}) {
            String output = entry.getKeyValuePairs().get(stream);
            if (output != null) emit("OUTPUT", test, output, stream);
        }
    }

    private synchronized boolean capture(byte[] bytes, int offset, int length, boolean stderr) {
        var scope = current.get();
        // A child can outlive the test that created it. Its later output belongs to the process.
        if (scope == null || !scope.open) return false;
        var buffer = stderr ? scope.stderr : scope.stdout;
        for (int i = offset; i < offset + length; i++) {
            int value = bytes[i] & 0xff;
            // At the chunk boundary, finish any in-flight UTF-8 character first.
            int size = buffer.size();
            if (size >= CHUNK_SIZE && ((value & 0xc0) != 0x80 || size == CHUNK_SIZE + 3)) flush(scope, stderr);
            buffer.write(value);
        }
        return true;
    }

    private void flush(Scope scope, boolean stderr) {
        var buffer = stderr ? scope.stderr : scope.stdout;
        if (buffer.size() > 0) {
            emit("OUTPUT", scope.test, buffer.toString(StandardCharsets.UTF_8), stderr ? "stderr" : "stdout");
            buffer.reset();
        }
    }

    private void emit(String kind, TestIdentifier test, String value, String extra) {
        try {
            TestEventFile.append(file, new TestEvent(TestEvent.Kind.valueOf(kind), test.getUniqueId(),
                    test.getParentId().orElse(""), test.getDisplayName(), test.isContainer(), value, extra));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static final class Scope {
        final TestIdentifier test;
        final Scope previous;
        final long started = System.nanoTime();
        final ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        final ByteArrayOutputStream stderr = new ByteArrayOutputStream();
        boolean open = true;

        Scope(TestIdentifier test, Scope previous) {
            this.test = test;
            this.previous = previous;
        }
    }

    private final class CaptureStream extends OutputStream {
        private final PrintStream fallback;
        private final boolean stderr;

        CaptureStream(PrintStream fallback, boolean stderr) {
            this.fallback = fallback;
            this.stderr = stderr;
        }

        @Override
        public void write(int value) {
            write(new byte[]{(byte) value}, 0, 1);
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            if (!capture(bytes, offset, length, stderr)) fallback.write(bytes, offset, length);
        }

        @Override
        public void flush() {
            fallback.flush();
        }
    }
}
