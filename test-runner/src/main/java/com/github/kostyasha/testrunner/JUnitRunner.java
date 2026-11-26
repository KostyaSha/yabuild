package com.github.kostyasha.testrunner;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Collectors;

/** Launches the adapter using the JUnit Platform and engines supplied by the caller. */
public final class JUnitRunner {
    private static final String PACKAGE = "com/github/kostyasha/testrunner/";

    private JUnitRunner() {}

    /** A null parallelism leaves the test suite's JUnit configuration in control. */
    public static int run(Path java, Path directory, Path classes, List<Path> classpath, Integer parallelism,
                          Consumer<TestEvent> events, Consumer<String> output)
            throws IOException, InterruptedException {
        return run(java, directory, classes, classpath, parallelism, 1, true, events, output);
    }

    /** Run at most {@code forks} test JVMs concurrently. Callbacks are serialized across forks. */
    public static int run(Path java, Path directory, Path classes, List<Path> classpath, Integer parallelism,
                          int forks, boolean reuseForks, Consumer<TestEvent> events, Consumer<String> output)
            throws IOException, InterruptedException {
        return run(java, directory, classes, classpath, parallelism, forks, reuseForks, null, events, output);
    }

    public static int runSelected(Path java, Path directory, Path classes, List<Path> classpath, Integer parallelism,
                                  String testId, Consumer<TestEvent> events, Consumer<String> output)
            throws IOException, InterruptedException {
        if (testId.isBlank() || testId.indexOf('\r') >= 0 || testId.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("Expected a single JUnit test ID");
        }
        return run(java, directory, classes, classpath, parallelism, 1, true,
                testId, events, output);
    }

    private static int run(Path java, Path directory, Path classes, List<Path> classpath, Integer parallelism,
                           int forks, boolean reuseForks, String testId,
                           Consumer<TestEvent> events, Consumer<String> output)
            throws IOException, InterruptedException {
        if (parallelism != null && parallelism < 1) {
            throw new IllegalArgumentException("JUnit parallelism must be a positive integer");
        }
        if (forks < 1) throw new IllegalArgumentException("JUnit forks must be a positive integer");

        var temp = Files.createTempDirectory("jvm-test-runner");
        try {
            Path worker = temp.resolve("worker.jar");
            writeWorker(worker);
            var entries = new ArrayList<>(List.of(worker, classes));
            entries.addAll(classpath);
            String paths = entries.stream().distinct().map(Path::toString).collect(Collectors.joining(File.pathSeparator));
            var command = List.of(java.toString(), "-ea", "-Dfile.encoding=UTF-8", "-cp", paths);
            String threads = parallelism == null ? "" : parallelism.toString();
            if (testId != null) {
                Path selection = Files.write(temp.resolve("selection"), List.of(testId));
                int status = execute(command, directory, temp, events, output,
                        "run-selected", classes.toString(), threads, temp.resolve("summary").toString(), selection.toString());
                if (status == 2) output.accept("No test found with ID " + testId);
                return status;
            }
            if (forks == 1 && reuseForks) {
                return execute(command, directory, temp, events, output,
                        "run", classes.toString(), threads, temp.resolve("summary").toString());
            }

            Path discovered = temp.resolve("discovered");
            Path discovery = Files.createDirectory(temp.resolve("discovery"));
            int exit = execute(command, directory, discovery, events, output,
                    "discover", classes.toString(), discovered.toString());
            if (exit != 0) return exit;
            var groups = groups(Files.readAllLines(discovered), forks, reuseForks);
            if (groups.isEmpty()) {
                output.accept("No tests found");
                return 2;
            }
            var jobs = new ArrayList<Callable<Summary>>();
            Object callbacks = new Object();
            Consumer<String> synchronizedOutput = line -> {
                synchronized (callbacks) { output.accept(line); }
            };
            for (int index = 0; index < groups.size(); index++) {
                String label = "fork-" + (index + 1);
                Path fork = Files.createDirectory(temp.resolve(label));
                Path selection = Files.write(fork.resolve("selection"), groups.get(index));
                Path summary = fork.resolve("summary");
                jobs.add(() -> {
                    Consumer<TestEvent> forkEvents = event -> {
                        synchronized (callbacks) { events.accept(prefixed(event, label)); }
                    };
                    int status = execute(command, directory, fork, forkEvents,
                            line -> synchronizedOutput.accept("[" + label + "] " + line),
                            "run", classes.toString(), threads, summary.toString(), selection.toString());
                    if (!Files.isRegularFile(summary)) {
                        throw new IOException("JUnit " + label + " terminated without a summary (exit code " + status + ")");
                    }
                    return Summary.read(summary, status);
                });
            }
            var result = runForks(jobs, Math.min(forks, groups.size()));
            output.accept("JUnit totals: " + result.found + " found, " + result.passed + " passed, "
                    + result.failed + " failed, " + result.skipped + " skipped, " + result.aborted + " aborted");
            if (result.error) return 1;
            if (result.found == 0) {
                output.accept("No tests found");
                return 2;
            }
            return 0;
        } finally {
            try (var paths = Files.walk(temp)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static int execute(List<String> base, Path directory, Path working, Consumer<TestEvent> events,
                               Consumer<String> output, String... arguments) throws IOException, InterruptedException {
        Path eventFile = Files.createFile(working.resolve("events"));
        var command = new ArrayList<>(base);
        command.add("-D" + ForkedTestRunner.EVENT_FILE_PROPERTY + "=" + eventFile);
        command.add("com.github.kostyasha.testrunner.JUnitWorker");
        command.addAll(List.of(arguments));
        return ForkedTestRunner.run(command, directory, eventFile, working.resolve("output"), events, output);
    }

    private static List<List<String>> groups(List<String> tests, int forks, boolean reuseForks) {
        if (!reuseForks) return tests.stream().map(List::of).toList();
        int width = Math.min(forks, tests.size());
        var groups = new ArrayList<List<String>>();
        for (int i = 0; i < width; i++) groups.add(new ArrayList<>());
        for (int i = 0; i < tests.size(); i++) groups.get(i % width).add(tests.get(i));
        return groups;
    }

    private static TestEvent prefixed(TestEvent event, String fork) {
        String prefix = fork + ":";
        return new TestEvent(event.kind(), prefix + event.id(),
                event.parentId().isEmpty() ? "" : prefix + event.parentId(), event.name(),
                event.suite(), event.value(), event.extra());
    }

    private static Summary runForks(List<Callable<Summary>> jobs, int forks) throws IOException, InterruptedException {
        var pool = Executors.newFixedThreadPool(forks);
        try {
            var total = new Summary(0, 0, 0, 0, 0, false);
            for (var future : pool.invokeAll(jobs)) total = total.add(future.get());
            return total;
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException error) throw error;
            if (e.getCause() instanceof RuntimeException error) throw error;
            throw new IOException("JUnit worker failed", e.getCause());
        } finally {
            pool.shutdownNow();
            boolean interrupted = false;
            while (!pool.isTerminated()) {
                try {
                    pool.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private record Summary(long found, long passed, long failed, long skipped, long aborted, boolean error) {
        static Summary read(Path path, int status) throws IOException {
            var counts = Files.readString(path).strip().split(" ");
            if (counts.length != 6) throw new IOException("Invalid JUnit summary: " + path);
            try {
                return new Summary(Long.parseLong(counts[0]), Long.parseLong(counts[1]), Long.parseLong(counts[2]),
                        Long.parseLong(counts[3]), Long.parseLong(counts[4]),
                        Long.parseLong(counts[5]) > 0 || (status != 0 && status != 2));
            } catch (NumberFormatException e) {
                throw new IOException("Invalid JUnit summary: " + path, e);
            }
        }

        Summary add(Summary other) {
            return new Summary(found + other.found, passed + other.passed, failed + other.failed,
                    skipped + other.skipped, aborted + other.aborted, error || other.error);
        }
    }

    private static void writeWorker(Path path) throws IOException {
        try (var jar = new JarOutputStream(Files.newOutputStream(path))) {
            // Build tools may embed this library in a fat JAR. Only the worker classes belong in the test JVM.
            for (String type : List.of("JUnitWorker", "JUnitEventListener", "JUnitEventListener$Scope",
                    "JUnitEventListener$CaptureStream", "TestEvent", "TestEvent$Kind", "TestEventFile")) {
                String resource = PACKAGE + type + ".class";
                jar.putNextEntry(new JarEntry(resource));
                try (var bytes = Objects.requireNonNull(JUnitRunner.class.getResourceAsStream("/" + resource), resource)) {
                    bytes.transferTo(jar);
                }
                jar.closeEntry();
            }
        }
    }
}
