package com.github.kostyasha.yabuild.tasks.maven;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.api.io.Product;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class MavenRepoCacheTest {
    @Test
    void sharesDownloadsAndRepairsCorruptionWithoutMixingRepositoryUrls(@TempDir Path directory) throws Exception {
        Path cache = directory.resolve("cache");
        Path firstDirectory = createModule(directory.resolve("first"));
        Path secondDirectory = createModule(directory.resolve("second"));
        Path mirrorDirectory = createModule(directory.resolve("mirror"));
        AtomicInteger requests = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/repo/org/example/sample/1.0/sample-1.0.jar", exchange -> {
            requests.incrementAndGet();
            reply(exchange, "release");
        });
        server.createContext("/mirror/org/example/sample/1.0/sample-1.0.jar", exchange -> {
            requests.incrementAndGet();
            reply(exchange, "mirror");
        });
        server.start();
        String address = "http://127.0.0.1:" + server.getAddress().getPort();
        var repo = new MavenRepo("fixture", address + "/repo");
        var workers = Executors.newFixedThreadPool(2);
        try (var first = openProject(firstDirectory, cache, repo);
             var second = openProject(secondDirectory, cache, new MavenRepo("fixture", address + "/repo/"))) {
            var start = new CountDownLatch(1);
            var firstResult = workers.submit(() -> {
                start.await();
                return download(first);
            });
            var secondResult = workers.submit(() -> {
                start.await();
                return download(second);
            });
            start.countDown();
            Path file = firstResult.get(20, TimeUnit.SECONDS);
            assertThat(secondResult.get(20, TimeUnit.SECONDS)).isEqualTo(file);
            assertThat(file.startsWith(cache.resolve("fixture"))).isTrue();
            assertThat(Files.readString(file)).isEqualTo("release");
            assertThat(requests.get()).isOne();

            Files.writeString(file, "corrupt");
            try (var repair = openProject(firstDirectory, cache, repo)) {
                assertThat(download(repair)).isEqualTo(file);
                assertThat(Files.readString(file)).isEqualTo("release");
            }
            assertThat(requests.get()).isEqualTo(2);

            try (var mirror = openProject(mirrorDirectory, cache, new MavenRepo("fixture", address + "/mirror"))) {
                Path mirrored = download(mirror);
                assertThat(mirrored).isNotEqualTo(file);
                assertThat(Files.readString(mirrored)).isEqualTo("mirror");
                assertThat(Files.readString(file)).isEqualTo("release");
            }
            assertThat(requests.get()).isEqualTo(3);
        } finally {
            workers.shutdownNow();
            server.stop(0);
        }

        try (var offline = openProject(createModule(directory.resolve("offline")), cache, repo)) {
            assertThat(Files.readString(download(offline))).isEqualTo("release");
        }
    }

    private static Path createModule(Path directory) throws IOException {
        Files.createDirectories(directory);
        Files.writeString(directory.resolve("yabuild_module.groovy"), """
                import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask
                tasks.register("deps", MavenRepoTask) {
                    artifacts = ["org.example:sample:1.0"]
                }
                """);
        return directory;
    }

    private static Project openProject(Path directory, Path cache, MavenRepo repo) {
        var project = new Project(directory.toFile());
        project.setDebug(false);
        project.loadProject();
        var task = (MavenRepoTask) project.getModuleRegistry().getTask("//:deps");
        task.cacheDirectory = cache.toString();
        task.mavenRepo = repo;
        return project;
    }

    private static Path download(Project project) {
        var plan = project.startTask("//:deps");
        assertThat(plan.getResult()).isEqualTo(TaskResult.SUCCESS);
        return ((Product) ((List<?>) plan.getLastTask().getOutput()).get(0)).getSrcFile().toPath();
    }

    private static void reply(HttpExchange exchange, String body) throws IOException {
        try (exchange) {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }
}
