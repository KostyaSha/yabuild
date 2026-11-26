package com.github.kostyasha.yabuild.idea;

import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.process.KillableProcessHandler;
import com.intellij.execution.process.ProcessEvent;
import com.intellij.execution.process.ProcessListener;
import com.intellij.execution.process.ProcessOutputType;
import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.util.EnvironmentUtil;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;

final class BuildProcess {
    static List<String> run(Path directory, String task, int jobs, BuildSession session,
                            ProgressIndicator indicator, BooleanSupplier disposed) throws Exception {
        Path file = Files.createTempFile("yabuild-events-", ".jsonl");
        try {
            var plugin = PluginManagerCore.getPlugin(PluginId.getId("com.github.kostyasha.yabuild"));
            Path cli = plugin.getPluginPath().resolve("cli/yabuild.jar");
            String jdk = EnvironmentUtil.getEnvironmentMap().get("JAVA_HOME");
            String java = SystemInfo.isWindows ? "java.exe" : "java";
            if (jdk != null && !jdk.isBlank()) java = Path.of(jdk, "bin", java).toString();
            var command = new GeneralCommandLine(java, "-jar", cli.toString(),
                    task == null ? "list" : "build", "-p", directory.toString(), "--events-file", file.toString())
                    .withWorkingDirectory(directory).withCharset(StandardCharsets.UTF_8);
            if (task != null) command.addParameters("-j", String.valueOf(jobs), task);
            var process = new KillableProcessHandler(command);
            try {
                process.addProcessListener(new ProcessListener() {
                    @Override
                    public void onTextAvailable(@NotNull ProcessEvent event, @NotNull Key outputType) {
                        if (outputType == ProcessOutputType.STDOUT || outputType == ProcessOutputType.STDERR) {
                            session.output(event.getText(), (ProcessOutputType) outputType);
                        }
                    }
                });
                process.startNotify();
                var tail = new EventTail();
                try (var input = Files.newInputStream(file)) {
                    do {
                        indicator.checkCanceled();
                        if (disposed.getAsBoolean()) throw new ProcessCanceledException();
                        tail.drain(input, session);
                    } while (!process.waitFor(50));
                    tail.drain(input, session);
                    if (process.getExitCode() != 0) throw new IOException("YABuild exited with code " + process.getExitCode());
                    if (tail.line.size() != 0) throw new IOException("Truncated YABuild event");
                    return session.complete(task == null);
                }
            } finally {
                if (!process.isProcessTerminated()) {
                    process.killProcess();
                    process.waitFor(5000);
                }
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
