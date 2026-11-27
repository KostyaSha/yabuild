package com.github.kostyasha.yabuild.plugins.toml;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.tasks.maven.MavenRepo;
import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask;
import com.github.kostyasha.yabuild.test.TempDirResourcesFactory;
import com.github.kostyasha.yabuild.test.TestResources;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TomlCatalogTest {
    @Test
    void downloadsCatalogArtifactsFromBothModuleLanguages(@TestResources(subdir = "projects/maven_catalog")
            @TempDir(factory = TempDirResourcesFactory.class) Path directory) throws IOException {
        AtomicInteger requests = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        for (String artifact : List.of("one", "two", "three")) {
            for (String version : List.of("1.0", "2.0")) {
                String jar = artifact + "-" + version + ".jar";
                server.createContext("/org/example/" + artifact + "/" + version + "/" + jar, exchange -> {
                    requests.incrementAndGet();
                    try (exchange; var output = exchange.getResponseBody()) {
                        exchange.sendResponseHeaders(200, jar.length());
                        output.write(jar.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                    }
                });
            }
        }
        server.start();
        var repo = new MavenRepo("fixture", "http://127.0.0.1:" + server.getAddress().getPort());
        try {
            try (var project = new Project(directory.toFile())) {
                project.loadProject();
                assertDownload(project, "//groovy:deps", repo, TaskResult.SUCCESS, "one-1.0.jar", "two-1.0.jar");
                assertDownload(project, "//kotlin:deps", repo, TaskResult.SUCCESS, "three-1.0.jar");
                assertDownload(project, "//groovy:depsFromTask", repo, TaskResult.SUCCESS, "three-1.0.jar");
            }
            assertThat(requests.get()).isEqualTo(3);
            try (var project = new Project(directory.toFile())) {
                project.loadProject();
                assertDownload(project, "//groovy:deps", repo, TaskResult.UPTODATE, "one-1.0.jar", "two-1.0.jar");
            }
            assertThat(requests.get()).isEqualTo(3);
            Path catalog = directory.resolve("libs.versions.toml");
            Files.writeString(catalog, Files.readString(catalog).replace("fixture = \"1.0\"", "fixture = \"2.0\""));
            try (var project = new Project(directory.toFile())) {
                project.loadProject();
                assertDownload(project, "//groovy:deps", repo, TaskResult.SUCCESS, "one-2.0.jar", "two-1.0.jar");
                assertDownload(project, "//kotlin:deps", repo, TaskResult.UPTODATE, "three-1.0.jar");
            }
            assertThat(requests.get()).isEqualTo(4);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void reportsInvalidCatalogEntriesWithFileAndAlias(@TempDir Path directory) throws IOException {
        Path catalog = directory.resolve("libs.versions.toml");
        Files.writeString(catalog, """
                [libraries]
                example = { module = "org.example:example", version.ref = "missing" }
                """);
        assertThatThrownBy(() -> TomlDependencyCatalog.read(catalog))
                .hasMessageContaining(catalog.toString())
                .hasMessageContaining("libraries.example")
                .hasMessageContaining("unknown version 'missing'");

        Files.writeString(catalog, "[libraries\n");
        assertThatThrownBy(() -> TomlDependencyCatalog.read(catalog))
                .hasMessageContaining("Invalid TOML catalog")
                .hasMessageContaining(catalog.toString());
    }

    private void assertDownload(Project project, String path, MavenRepo repo, TaskResult expected, String... files)
            throws IOException {
        var download = (MavenRepoTask) project.getModuleRegistry().getTask(path);
        download.mavenRepo = repo;
        download.cacheDirectory = project.file("maven-cache").getAbsolutePath();
        assertThat(project.startTask(path).getResult()).isEqualTo(expected);
        assertThat((List<?>) download.getOutput()).hasSize(files.length);
        var products = (List<?>) download.getOutput();
        for (int i = 0; i < files.length; i++) {
            Product product = (Product) products.get(i);
            assertThat(product.getSrcFile().getName()).isEqualTo(files[i]);
            assertThat(Files.readString(product.getSrcFile().toPath())).isEqualTo(files[i]);
        }
    }
}
