package com.github.kostyasha.yabuild.tasks.maven;

import com.github.kostyasha.yabuild.commands.CLI;
import org.apache.commons.codec.digest.DigestUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.SocketException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;

// A distribution build runs the module tests itself. Enable this test only for a dedicated invocation.
@EnabledIfEnvironmentVariable(named = "YABUILD_DIST_CACHE_IT", matches = "1")
class DistMavenCacheIT {
    private static final List<String> MODULES =
            List.of("core", "groovy-dsl", "kotlin-dsl", "test-runner", "tests", "extensions", "idea-plugin");

    @Test
    void buildsTwoDistributionsWithOneRoundOfMavenDownloads(
            @TempDir(cleanup = CleanupMode.ON_SUCCESS) Path work) throws Exception {
        Path source = Path.of("..").toRealPath();
        Path cold = copySources(source, work.resolve("cold"));
        Path warm = copySources(source, work.resolve("warm"));
        Path home = Files.createDirectory(work.resolve("home"));
        Path cache = home.resolve(".yabuild/cache/maven/maven-central");

        assertThat(cache).doesNotExist();
        List<String> coldLog = buildDist(cold, home, work.resolve("cold.log"), List.of());
        Map<Path, CachedJar> downloaded = cachedJars(cache);
        assertThat(downloaded).isNotEmpty();
        assertThat(centralRequests(coldLog)).isEqualTo(downloaded.size());
        try (var files = Files.walk(cache)) {
            assertThat(files.filter(path -> path.toString().endsWith(".pom")))
                    .as("POMs cached while building from locks").isEmpty();
        }

        var executor = Executors.newSingleThreadExecutor();
        try (var proxy = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))) {
            var connections = executor.submit(() -> rejectConnections(proxy));
            var proxyOptions = List.of("-Dhttps.proxyHost=127.0.0.1", "-Dhttps.proxyPort=" + proxy.getLocalPort());
            List<String> warmLog;
            try {
                warmLog = buildDist(warm, home, work.resolve("warm.log"), proxyOptions);
            } finally {
                proxy.close();
            }
            assertThat(connections.get(10, TimeUnit.SECONDS)).as("HTTPS connections during second build").isZero();
            assertThat(centralRequests(warmLog)).isZero();
            assertThat(cachedJars(cache)).isEqualTo(downloaded);
        } finally {
            executor.shutdownNow();
        }
    }

    private static Path copySources(Path source, Path destination) throws IOException {
        Files.createDirectory(destination);
        for (String file : List.of("yabuild_project.kts", "yabuild_module.kts", "libs.versions.toml",
                "runtime-deps.lock", "test-deps.lock", "README.md", "LICENSE", "VERSION")) {
            Files.copy(source.resolve(file), destination.resolve(file));
        }
        copyTree(source.resolve("docs"), destination.resolve("docs"));
        Files.createDirectory(destination.resolve("src"));
        copyTree(source.resolve("src/dist"), destination.resolve("src/dist"));
        for (String module : MODULES) {
            Path target = Files.createDirectory(destination.resolve(module));
            Files.copy(source.resolve(module).resolve("yabuild_module.kts"), target.resolve("yabuild_module.kts"));
            copyTree(source.resolve(module).resolve("src"), target.resolve("src"));
        }
        return destination;
    }

    private static void copyTree(Path source, Path destination) throws IOException {
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
                if (Set.of("target", ".yabuild").contains(directory.getFileName().toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                Files.createDirectory(destination.resolve(source.relativize(directory)));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.copy(file, destination.resolve(source.relativize(file)));
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static List<String> buildDist(Path project, Path home, Path log, List<String> options)
            throws Exception {
        String executable = java.io.File.separatorChar == '\\' ? "java.exe" : "java";
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", executable).toString(),
                "-Duser.home=" + home, "-Djdk.httpclient.HttpClient.log=requests"));
        command.addAll(options);
        command.addAll(List.of("-cp", System.getProperty("java.class.path"), CLI.class.getName(),
                "build", "--console", "plain", "//:dist"));
        var builder = new ProcessBuilder(command).directory(project.toFile()).redirectErrorStream(true)
                .redirectOutput(log.toFile());
        builder.environment().remove("YABUILD_DIST_CACHE_IT");
        Process process = builder.start();
        try {
            if (!process.waitFor(5, TimeUnit.MINUTES)) {
                fail("//:dist timed out. See " + log);
            }
            assertThat(process.exitValue()).as("//:dist in %s. See %s", project, log).isZero();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }

        Path dist = project.resolve("target/yabuild/dist");
        String version = Files.readString(project.resolve("VERSION")).trim();
        String binaryName = "yabuild-" + version + "-bin.zip";
        try (var files = Files.list(dist)) {
            assertThat(files.map(path -> path.getFileName().toString()).toList()).contains(
                    binaryName, binaryName + ".sha256", "yabuild-docs.zip");
        }
        Path binaryZip = dist.resolve(binaryName);
        try (var archive = new ZipFile(binaryZip.toFile()); var bytes = Files.newInputStream(binaryZip)) {
            assertThat(archive.stream().map(entry -> entry.getName()).toList()).contains(
                    "yabuild/bin/yabuild", "yabuild/bin/yabuild.cmd", "yabuild/lib/core.jar", "yabuild/lib/extensions.jar",
                    "yabuild/lib/groovy-dsl.jar", "yabuild/lib/kotlin-dsl.jar", "yabuild/lib/test-runner.jar");
            assertThat(Files.readString(dist.resolve(binaryName + ".sha256")))
                    .isEqualTo(DigestUtils.sha256Hex(bytes) + "  " + binaryName + "\n");
        }
        return Files.readAllLines(log);
    }

    private static long centralRequests(List<String> log) {
        return log.stream().filter(line -> line.contains("REQUEST: https://repo.maven.apache.org/maven2/")).count();
    }

    private static int rejectConnections(ServerSocket proxy) throws IOException {
        int connections = 0;
        while (!proxy.isClosed()) {
            try (var rejected = proxy.accept()) {
                connections++;
            } catch (SocketException e) {
                if (!proxy.isClosed()) throw e;
            }
        }
        return connections;
    }

    private static Map<Path, CachedJar> cachedJars(Path cache) throws IOException {
        Map<Path, CachedJar> jars = new HashMap<>();
        try (var files = Files.walk(cache)) {
            for (Path path : files.filter(file -> Files.isRegularFile(file) && file.toString().endsWith(".jar")).toList()) {
                try (var bytes = Files.newInputStream(path)) {
                    jars.put(cache.relativize(path), new CachedJar(DigestUtils.sha256Hex(bytes), Files.getLastModifiedTime(path)));
                }
            }
        }
        return jars;
    }

    private record CachedJar(String checksum, FileTime modifiedAt) {}
}
