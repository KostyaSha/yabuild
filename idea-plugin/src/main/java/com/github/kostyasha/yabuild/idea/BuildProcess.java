package com.github.kostyasha.yabuild.idea;

import com.intellij.execution.ExecutionException;
import com.intellij.execution.configuration.EnvironmentVariablesData;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.process.KillableProcessHandler;
import com.intellij.execution.process.ProcessEvent;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.process.ProcessListener;
import com.intellij.execution.process.ProcessOutputType;
import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.util.SystemInfo;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

final class BuildProcess implements AutoCloseable {
    static final String WRAPPER_NAME = SystemInfo.isWindows ? "yabuildw.cmd" : "yabuildw";

    record RunOptions(String javaHome, List<String> vmOptions, List<String> arguments, EnvironmentVariablesData environment) {
        static final RunOptions DEFAULT = new RunOptions(null, List.of(), List.of(), EnvironmentVariablesData.DEFAULT);

        RunOptions withVmOption(String option) {
            var options = new ArrayList<>(vmOptions);
            options.add(option);
            return new RunOptions(javaHome, List.copyOf(options), arguments, environment);
        }
    }

    final KillableProcessHandler process;
    private final Path file;
    private final BuildSession session;
    private final boolean loading;

    private BuildProcess(KillableProcessHandler process, Path file, BuildSession session, boolean loading) {
        this.process = process;
        this.file = file;
        this.session = session;
        this.loading = loading;
    }

    static BuildProcess create(Path directory, String task, Integer jobs, boolean explain, BuildSession session,
                               List<String> rerun, List<String> alwaysRun, String testId)
            throws IOException, ExecutionException {
        return create(directory, task == null ? List.of() : List.of(task), jobs, explain, session,
                rerun, alwaysRun, testId, RunOptions.DEFAULT);
    }

    private static BuildProcess create(Path directory, List<String> tasks, Integer jobs, boolean explain, BuildSession session,
                                       List<String> rerun, List<String> alwaysRun, String testId, RunOptions options)
            throws IOException, ExecutionException {
        Path file = Files.createTempFile("yabuild-events-", ".jsonl");
        try {
            boolean loading = tasks.isEmpty() && rerun.isEmpty();
            var command = buildCommand(directory, file, tasks, jobs, explain, rerun, alwaysRun, testId, options);
            var process = new KillableProcessHandler(command);
            process.addProcessListener(new ProcessListener() {
                @Override
                public void onTextAvailable(@NotNull ProcessEvent event, @NotNull Key outputType) {
                    if (outputType == ProcessOutputType.STDOUT || outputType == ProcessOutputType.STDERR) {
                        session.output(event.getText(), (ProcessOutputType) outputType);
                    }
                }
            });
            session.bindProcess(process);
            return new BuildProcess(process, file, session, loading);
        } catch (IOException | ExecutionException | RuntimeException e) {
            Files.deleteIfExists(file);
            throw e;
        }
    }

    private static GeneralCommandLine buildCommand(Path directory, Path file, List<String> tasks, Integer jobs, boolean explain,
                                                   List<String> rerun, List<String> alwaysRun, String testId, RunOptions options)
            throws IOException {
        boolean loading = tasks.isEmpty() && rerun.isEmpty();
        var command = configuredLauncher(directory, options, true)
                .withParameters(loading ? "list" : "build", "-p", directory.toString(), "--events-file", file.toString());
        if (!loading) {
            if (jobs != null) command.addParameters("-j", jobs.toString());
            if (explain) command.addParameter("--explain");
            var forced = new LinkedHashSet<>(alwaysRun);
            forced.addAll(rerun);
            if (!forced.isEmpty()) command.addParameters("--always-run", String.join(",", forced));
        }
        if (testId != null) command.addParameters("--test-id", testId);
        command.addParameters(options.arguments());
        command.addParameters(rerun);
        command.addParameters(tasks);
        return command;
    }

    static ProcessHandler startInIde(Project project, Path directory, String title, List<String> tasks,
                                     Integer jobs, boolean explain, List<String> alwaysRun,
                                     BuildSession.TaskActions actions, RunOptions options) throws ExecutionException {
        var session = new BuildSession(project, directory, title, false, actions);
        BuildProcess build;
        try {
            build = create(directory, tasks, jobs, explain, session, List.of(), alwaysRun, null, options);
        } catch (IOException | ExecutionException | RuntimeException e) {
            session.abort(e.toString());
            throw new ExecutionException(e);
        }

        // The IDEA runner calls startNotify. Consume structured build events separately from the Run console.
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try (build) {
                build.await(project::isDisposed);
            } catch (ProcessCanceledException e) {
                session.abort(null);
            } catch (Exception e) {
                session.abort(e.toString());
            }
        });
        return build.process;
    }

    static GeneralCommandLine launcher(Path directory, String vmOption, boolean useWrapper) throws IOException {
        var options = vmOption == null ? RunOptions.DEFAULT : RunOptions.DEFAULT.withVmOption(vmOption);
        return configuredLauncher(directory, options, useWrapper);
    }

    private static GeneralCommandLine configuredLauncher(Path directory, RunOptions options, boolean useWrapper) throws IOException {
        var command = new GeneralCommandLine().withWorkingDirectory(directory).withCharset(StandardCharsets.UTF_8);
        options.environment().configureCommandLine(command, true);
        if (options.javaHome() != null) command.withEnvironment("JAVA_HOME", options.javaHome());

        Path wrapper = directory.resolve(WRAPPER_NAME);
        if (useWrapper && Files.isRegularFile(wrapper)) {
            if (!SystemInfo.isWindows && !Files.isExecutable(wrapper)) {
                throw new IOException("YABuild wrapper is not executable: " + wrapper);
            }
            command.setExePath(wrapper.toString());
            command.withEnvironment("YABUILD_WRAPPER_FALLBACK_JAR", bundledCli().toString());
            if (!options.vmOptions().isEmpty()) {
                String inherited = command.getEffectiveEnvironment().get("JDK_JAVA_OPTIONS");
                String vmOptions = options.vmOptions().stream().map(BuildProcess::quoteJavaOption).collect(Collectors.joining(" "));
                command.withEnvironment("JDK_JAVA_OPTIONS", inherited == null ? vmOptions : inherited + " " + vmOptions);
            }
            return command;
        }

        Path cli = bundledCli();
        String jdk = command.getEffectiveEnvironment().get("JAVA_HOME");
        String java = SystemInfo.isWindows ? "java.exe" : "java";
        command.setExePath(jdk == null || jdk.isBlank() ? java : Path.of(jdk, "bin", java).toString());
        command.addParameters(options.vmOptions());
        String extraClasspath = command.getEffectiveEnvironment().get("YABUILD_CLASSPATH");
        if (!useWrapper && extraClasspath != null && !extraClasspath.isBlank()) {
            return command.withParameters("-cp", cli + File.pathSeparator + extraClasspath,
                    "com.github.kostyasha.yabuild.commands.CLI");
        }
        return command.withParameters("-jar", cli.toString());
    }

    private static String quoteJavaOption(String option) {
        // The Java launcher concatenates adjacent quoted segments and does not escape quotes with backslashes.
        return "\"" + option.replace("\"", "\"'\"'\"") + "\"";
    }

    static Path bundledCli() {
        var plugin = PluginManagerCore.getPlugin(PluginId.getId("com.github.kostyasha.yabuild"));
        return plugin.getPluginPath().resolve("cli/yabuild.jar");
    }

    List<String> await(BooleanSupplier disposed) throws IOException {
        var tail = new EventTail();
        try (var input = Files.newInputStream(file)) {
            do {
                checkCanceled(disposed);
                tail.drain(input, session);
            } while (!process.waitFor(50));
            checkCanceled(disposed);
            tail.drain(input, session);
            checkCanceled(disposed);
            if (process.getExitCode() != 0) throw new IOException("YABuild exited with code " + process.getExitCode());
            if (tail.line.size() != 0) throw new IOException("Truncated YABuild event");
            return session.complete(loading);
        }
    }

    private void checkCanceled(BooleanSupplier disposed) {
        ProgressManager.checkCanceled();
        if (disposed.getAsBoolean() || session.isStopRequested()
                || Boolean.TRUE.equals(process.getUserData(ProcessHandler.TERMINATION_REQUESTED))) {
            throw new ProcessCanceledException();
        }
    }

    @Override
    public void close() throws IOException {
        try {
            if (!process.isProcessTerminated()) {
                process.killProcess();
                process.waitFor(5000);
            }
        } finally {
            Files.deleteIfExists(file);
        }
    }

    // EOF is temporary while the child runs. Keep partial lines, including split UTF-8 characters.
    private static final class EventTail {
        final ByteArrayOutputStream line = new ByteArrayOutputStream();
        final byte[] buffer = new byte[8192];

        void drain(InputStream input, BuildSession session) throws IOException {
            int count;
            while ((count = input.read(buffer)) != -1) {
                int start = 0;
                for (int i = 0; i < count; i++) {
                    if (buffer[i] == '\n') {
                        line.write(buffer, start, i - start);
                        session.event(line.toString(StandardCharsets.UTF_8));
                        line.reset();
                        start = i + 1;
                    }
                }
                line.write(buffer, start, count - start);
            }
        }
    }
}
