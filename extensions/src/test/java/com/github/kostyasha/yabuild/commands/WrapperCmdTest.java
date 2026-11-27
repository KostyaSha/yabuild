package com.github.kostyasha.yabuild.commands;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WrapperCmdTest {
    @TempDir
    Path project;

    @Test
    void discoversCommandAndUpdatesGeneratedWrapper() throws Exception {
        Path jar = project.resolve("local distribution.jar");
        var manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, CLI.class.getName());
        try (var output = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
            output.putNextEntry(new JarEntry("com/github/kostyasha/yabuild/commands/CLI.class"));
            output.closeEntry();
            output.putNextEntry(new JarEntry("picocli/CommandLine.class"));
            output.closeEntry();
        }

        assertEquals(0, execute("--distribution", jar.toString()));
        assertTrue(Files.isRegularFile(project.resolve("yabuildw")));
        assertTrue(Files.isRegularFile(project.resolve("yabuildw.cmd")));
        assertTrue(Files.isRegularFile(project.resolve("yabuild/wrapper/YabuildBootstrap.java")));
        var local = properties();
        assertEquals(jar.toUri().toASCIIString(), local.getProperty("distributionUrl"));
        var digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar));
        assertEquals(HexFormat.of().formatHex(digest), local.getProperty("distributionSha256"));

        var url = "https://example.org/releases/yabuild.jar";
        var sha256 = "a".repeat(64);
        assertEquals(0, execute("--distribution", url, "--sha256", sha256));
        var updated = properties();
        assertEquals(url, updated.getProperty("distributionUrl"));
        assertEquals(sha256, updated.getProperty("distributionSha256"));
    }

    @Test
    void requiresChecksumForRemoteDistribution() {
        assertEquals(CommandLine.ExitCode.USAGE, execute("--distribution", "https://example.org/yabuild.jar"));
        assertFalse(Files.exists(project.resolve("yabuildw")));
    }

    @Test
    void installsZipAndReusesExtractedDistribution() throws Exception {
        Path archive = createDistributionZip();
        assertEquals(0, execute("--distribution", archive.toString()));
        String sha256 = properties().getProperty("distributionSha256");
        Path installed = project.resolve("home/.yabuild/cache/wrapper").resolve(sha256).resolve("yabuild");

        var first = bootstrap();
        assertEquals(0, first.exitCode(), first.output());
        assertTrue(first.output().contains(installed.resolve("lib") + File.separator + "*"));
        assertTrue(Files.isRegularFile(installed.resolve("lib/extensions.jar")));

        Files.delete(archive);
        assertEquals(first, bootstrap());
    }

    @Test
    void rejectsZipChangedAfterPinningItsChecksum() throws Exception {
        Path archive = createDistributionZip();
        assertEquals(0, execute("--distribution", archive.toString()));
        Files.writeString(archive, "changed after wrapper generation");

        var result = bootstrap();
        assertEquals(1, result.exitCode());
        assertTrue(result.output().contains("Distribution SHA-256 mismatch"));
        Path cache = project.resolve("home/.yabuild/cache/wrapper").resolve(properties().getProperty("distributionSha256"));
        assertFalse(Files.exists(cache.resolve("yabuild")));
    }

    private Path createDistributionZip() throws IOException {
        Path archive = project.resolve("yabuild-bin.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            for (String name : List.of("bin/yabuild", "bin/yabuild.cmd", "lib/core.jar", "lib/extensions.jar")) {
                zip.putNextEntry(new ZipEntry("yabuild/" + name));
                zip.closeEntry();
            }
        }
        return archive;
    }

    private BootstrapResult bootstrap() throws IOException, InterruptedException {
        String executable = File.separatorChar == '\\' ? "java.exe" : "java";
        Path java = Path.of(System.getProperty("java.home"), "bin", executable);
        var process = new ProcessBuilder(java.toString(), "-Duser.home=" + project.resolve("home"),
                "yabuild/wrapper/YabuildBootstrap.java").directory(project.toFile()).redirectErrorStream(true).start();
        try (var output = process.getInputStream()) {
            String text = new String(output.readAllBytes(), StandardCharsets.UTF_8);
            return new BootstrapResult(process.waitFor(), text);
        }
    }

    private record BootstrapResult(int exitCode, String output) {}

    @Test
    void rejectsJarWithoutRunnableCli() throws IOException {
        Path jar = project.resolve("library.jar");
        try (var output = new JarOutputStream(Files.newOutputStream(jar))) {
            output.finish();
        }
        assertEquals(CommandLine.ExitCode.USAGE, execute("--distribution", jar.toString()));
        assertFalse(Files.exists(project.resolve("yabuildw")));
    }

    @Test
    void preservesCustomWrapper() throws IOException {
        Path custom = project.resolve("yabuildw.cmd");
        Files.writeString(custom, "@echo custom wrapper");
        assertEquals(CommandLine.ExitCode.USAGE, execute("--distribution", "https://example.org/yabuild.jar",
                "--sha256", "a".repeat(64)));
        assertEquals("@echo custom wrapper", Files.readString(custom));
        assertFalse(Files.exists(project.resolve("yabuildw")));
    }

    private int execute(String... arguments) {
        var command = CLI.getCommandLine();
        var output = new PrintWriter(new StringWriter());
        command.setOut(output);
        command.setErr(output);
        String[] args = new String[arguments.length + 3];
        args[0] = "wrapper";
        args[1] = "-p";
        args[2] = project.toString();
        System.arraycopy(arguments, 0, args, 3, arguments.length);
        return command.execute(args);
    }

    private Properties properties() throws IOException {
        var result = new Properties();
        try (var input = Files.newInputStream(project.resolve("yabuild/wrapper/yabuild-wrapper.properties"))) {
            result.load(input);
        }
        return result;
    }
}
