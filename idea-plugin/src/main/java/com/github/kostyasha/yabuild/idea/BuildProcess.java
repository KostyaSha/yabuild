package com.github.kostyasha.yabuild.idea;

import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.process.KillableProcessHandler;
import com.intellij.execution.process.ProcessEvent;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.process.ProcessListener;
import com.intellij.execution.process.ProcessOutputType;
import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.util.EnvironmentUtil;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BooleanSupplier;

final class BuildProcess implements AutoCloseable {
    static final String WRAPPER_NAME = SystemInfo.isWindows ? "yabuildw.cmd" : "yabuildw";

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

    static BuildProcess create(Path directory, String task, Integer jobs, boolean explain, BuildSession session, String vmOption,
                               List<String> rerun, List<String> alwaysRun, String testId)
            throws IOException, com.intellij.execution.ExecutionException {
        Path file = Files.createTempFile("yabuild-events-", ".jsonl");
        try {
            boolean loading = task == null && rerun.isEmpty();
            var command = launcher(directory, vmOption)
                    .withParameters(loading ? "list" : "build", "-p", directory.toString(), "--events-file", file.toString());
            if (!loading) {
                if (jobs != null) command.addParameters("-j", jobs.toString());
                if (explain) command.addParameter("--explain");
                var forced = new LinkedHashSet<>(alwaysRun);
                forced.addAll(rerun);
                if (!forced.isEmpty()) command.addParameters("--always-run", String.join(",", forced));
            }
            if (testId != null) command.addParameters("--test-id", testId);
            rerun.forEach(command::addParameter);
            if (task != null) command.addParameter(task);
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
        } catch (IOException | com.intellij.execution.ExecutionException | RuntimeException e) {
            Files.deleteIfExists(file);
            throw e;
        }
    }

    private static GeneralCommandLine launcher(Path directory, String vmOption) throws IOException {
        return launcher(directory, vmOption, true);
    }

    static GeneralCommandLine launcher(Path directory, String vmOption, boolean useWrapper) throws IOException {
        var command = new GeneralCommandLine().withWorkingDirectory(directory).withCharset(StandardCharsets.UTF_8);
        Path wrapper = directory.resolve(WRAPPER_NAME);
        var plugin = PluginManagerCore.getPlugin(PluginId.getId("com.github.kostyasha.yabuild"));
        Path cli = plugin.getPluginPath().resolve("cli/yabuild.jar");
        if (useWrapper && Files.isRegularFile(wrapper)) {
            if (!SystemInfo.isWindows && !Files.isExecutable(wrapper)) {
                throw new IOException("YABuild wrapper is not executable: " + wrapper);
            }
            command.setExePath(wrapper.toString());
            command.withEnvironment("YABUILD_WRAPPER_FALLBACK_JAR", cli.toString());
            if (vmOption != null) {
                String inherited = command.getEffectiveEnvironment().get("JDK_JAVA_OPTIONS");
                command.withEnvironment("JDK_JAVA_OPTIONS", inherited == null ? vmOption : inherited + " " + vmOption);
            }
            return command;
        }

        String jdk = EnvironmentUtil.getEnvironmentMap().get("JAVA_HOME");
        String java = SystemInfo.isWindows ? "java.exe" : "java";
        command.setExePath(jdk == null || jdk.isBlank() ? java : Path.of(jdk, "bin", java).toString());
        if (vmOption != null) command.addParameter(vmOption);
        String extraClasspath = command.getEffectiveEnvironment().get("YABUILD_CLASSPATH");
        if (!useWrapper && extraClasspath != null && !extraClasspath.isBlank()) {
            return command.withParameters("-cp", cli + File.pathSeparator + extraClasspath,
                    "com.github.kostyasha.yabuild.commands.CLI");
        }
        return command.withParameters("-jar", cli.toString());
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
