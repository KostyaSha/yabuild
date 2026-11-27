package com.github.kostyasha.yabuild.tasks.maven;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.build.BuildPlan;
import com.sun.net.httpserver.HttpServer;
import org.apache.commons.codec.digest.DigestUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MavenTransitiveResolutionTest {
    @Test
    void resolvesPomGraphAndReplaysLockWithOnlyArtifactRequests(@TempDir Path work) throws Exception {
        var requests = Collections.synchronizedList(new ArrayList<String>());
        var poms = new HashMap<String, String>();
        addPom(poms, "app", 1, dependency("library", 1, "<scope>runtime</scope>")
                + dependency("shared", 1, "") + dependency("tests", 1, "<scope>test</scope>")
                + dependency("provided", 1, "<scope>provided</scope>")
                + dependency("optional", 1, "<optional>true</optional>"));
        addPom(poms, "library", 1, dependency("leaf", 1, ""));
        addPom(poms, "leaf", 1, "");
        addPom(poms, "shared", 1, "");
        addPom(poms, "shared", 2, "");
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                String path = exchange.getRequestURI().getPath();
                requests.add(path);
                String body = poms.get(path);
                if (path.endsWith(".jar")) body = path;
                if (body == null) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            var repo = new MavenRepo("fixture", "http://127.0.0.1:" + server.getAddress().getPort());
            var roots = List.of("org.example:app:1", "org.example:shared:2");

            try (var project = openProject(work.resolve("direct"), work.resolve("direct-cache"), repo,
                    MavenResolution.DIRECT, roots)) {
                assertThat(build(project)).containsExactly("app-1.jar", "shared-2.jar");
            }
            assertThat(requests).hasSize(2).allMatch(path -> path.endsWith(".jar"));

            requests.clear();
            Path resolved = work.resolve("resolved");
            Path lock = resolved.resolve("dependencies.lock");
            List<String> expected = List.of("app-1.jar", "library-1.jar", "leaf-1.jar", "shared-2.jar");
            try (var project = openProject(resolved, work.resolve("resolver-cache"), repo,
                    MavenResolution.TRANSITIVE, roots)) {
                assertThat(build(project)).containsExactlyElementsOf(expected);
            }
            assertThat(Files.readString(lock)).contains("org.example:library:1", "org.example:leaf:1")
                    .doesNotContain("org.example:shared:1", "org.example:optional:1");
            assertThat(requests).anyMatch(path -> path.endsWith("/app-1.pom"));

            requests.clear();
            try (var project = openProject(resolved, work.resolve("locked-cache"), repo,
                    MavenResolution.LOCKED, roots)) {
                assertThat(build(project)).containsExactlyElementsOf(expected);
            }
            assertThat(requests).hasSize(expected.size()).allMatch(path -> path.endsWith(".jar"));

            requests.clear();
            Path cachedLibrary;
            try (var project = openProject(resolved, work.resolve("locked-cache"), repo,
                    MavenResolution.LOCKED, roots)) {
                var plan = project.startTask("//:deps");
                assertThat(plan.getLastTask().getResult()).isEqualTo(TaskResult.UPTODATE);
                assertThat(outputNames(plan)).containsExactlyElementsOf(expected);
                cachedLibrary = outputProducts(plan).get(1).getSrcFile().toPath();
            }
            assertThat(requests).isEmpty();

            Files.delete(cachedLibrary);
            try (var project = openProject(resolved, work.resolve("locked-cache"), repo,
                    MavenResolution.LOCKED, roots)) {
                assertThat(build(project)).containsExactlyElementsOf(expected);
            }
            assertThat(requests).containsExactly("/org/example/library/1/library-1.jar");

            requests.clear();
            Files.writeString(cachedLibrary, "damaged cache entry");
            try (var project = openProject(resolved, work.resolve("locked-cache"), repo,
                    MavenResolution.LOCKED, roots)) {
                assertThat(build(project)).containsExactlyElementsOf(expected);
            }
            assertThat(requests).containsExactly("/org/example/library/1/library-1.jar");

            requests.clear();
            MavenDependencyLock.write(lock, roots.stream().map(MavenArtifact::parseLib).toList(),
                    List.of("org.example:shared:2", "org.example:app:1").stream().map(MavenArtifact::parseLib).toList());
            try (var project = openProject(resolved, work.resolve("locked-cache"), repo,
                    MavenResolution.LOCKED, roots)) {
                assertThat(build(project)).containsExactly("shared-2.jar", "app-1.jar");
            }
            assertThat(requests).isEmpty();

            try (var project = openProject(resolved, work.resolve("locked-cache"), repo,
                    MavenResolution.LOCKED, roots.subList(0, 1))) {
                assertThat(project.startTask("//:deps").getResult()).isEqualTo(TaskResult.FAIL);
            }
            assertThat(requests).isEmpty();
        } finally {
            server.stop(0);
        }
    }

    private static void addPom(Map<String, String> poms, String artifact, int version, String dependencies) {
        String path = "/org/example/%s/%d/%s-%d.pom".formatted(artifact, version, artifact, version);
        String pom = """
                <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>org.example</groupId>
                  <artifactId>%s</artifactId>
                  <version>%d</version>
                  <dependencies>%s</dependencies>
                </project>
                """.formatted(artifact, version, dependencies);
        poms.put(path, pom);
        poms.put(path + ".sha1", DigestUtils.sha1Hex(pom));
    }

    private static String dependency(String artifact, int version, String options) {
        return """
                <dependency>
                  <groupId>org.example</groupId>
                  <artifactId>%s</artifactId>
                  <version>%d</version>
                  %s
                </dependency>
                """.formatted(artifact, version, options);
    }

    private static Project openProject(Path directory, Path cache, MavenRepo repo, MavenResolution mode,
                                       List<String> roots) throws IOException {
        Files.createDirectories(directory);
        Files.writeString(directory.resolve("yabuild_project.groovy"), """
                import com.github.kostyasha.yabuild.plugins.toml.TomlCatalogProjectPlugin
                services { apply(TomlCatalogProjectPlugin) }
                """);
        String catalog = """
                [libraries]
                first = "%s"
                second = "%s"
                [bundles]
                roots = %s
                """.formatted(roots.get(0), "org.example:shared:2",
                roots.size() == 2 ? "[\"first\", \"second\"]" : "[\"first\"]");
        Files.writeString(directory.resolve("libs.versions.toml"), catalog);
        String lock = mode == MavenResolution.DIRECT ? "" : "lockFile = 'dependencies.lock'";
        Files.writeString(directory.resolve("yabuild_module.groovy"), """
                import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask
                import com.github.kostyasha.yabuild.tasks.maven.MavenResolution

                tasks.register("deps", MavenRepoTask) {
                    artifacts = libs.bundle("roots")
                    resolution = MavenResolution.%s
                    %s
                }
                """.formatted(mode, lock));
        var project = new Project(directory.toFile());
        project.setDebug(false);
        project.loadProject();
        var task = (MavenRepoTask) project.getModuleRegistry().getTask("//:deps");
        task.cacheDirectory = cache.toString();
        task.mavenRepo = repo;
        return project;
    }

    private static List<String> build(Project project) {
        var plan = project.startTask("//:deps");
        assertThat(plan.getLastTask().getResult()).isEqualTo(TaskResult.SUCCESS);
        return outputNames(plan);
    }

    private static List<String> outputNames(BuildPlan plan) {
        return outputProducts(plan).stream().map(product -> product.getSrcFile().getName()).toList();
    }

    private static List<Product> outputProducts(BuildPlan plan) {
        return ((List<?>) plan.getLastTask().getOutput()).stream()
                .map(Product.class::cast).toList();
    }
}
