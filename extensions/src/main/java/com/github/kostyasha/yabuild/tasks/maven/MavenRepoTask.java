package com.github.kostyasha.yabuild.tasks.maven;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

@Task(sharedTypes = MavenRepo.class)
public class MavenRepoTask extends AbstractTask {
    @Input(required = false)
    public MavenRepo mavenRepo = MavenRepo.MAVEN_CENTRAL;

    @Input
    public List<String> artifacts;

    @Output
    List<Product> out = new ArrayList<>();

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        var coordinates = new LinkedHashSet<>(artifacts).stream().map(MavenArtifact::parseLib).toList();
        var client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(60))
                .build();
        var downloads = new ArrayList<Product>();
        for (MavenArtifact artifact : coordinates) {
            var path = dir("tmp").toPath().resolve(artifact.getPath());
            try {
                download(client, artifact, path);
                downloads.add(Product.newProduct(path.toFile()).fingerprint());
            } catch (IOException e) {
                throw new YABuildException("Cannot download " + artifact.getPath() + " from " + mavenRepo.getUrl(), e);
            }
        }
        out = downloads;
        out.forEach(this::logln);
    }

    private void download(HttpClient client, MavenArtifact artifact, Path path)
            throws IOException, InterruptedException {
        var baseUrl = mavenRepo.getUrl();
        var separator = baseUrl.endsWith("/") ? "" : "/";
        var uri = URI.create(baseUrl + separator + artifact.getPath());
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60)).GET().build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (var body = response.body()) {
            if (response.statusCode() != 200) {
                throw new YABuildException("Maven repository returned HTTP " + response.statusCode() + " for " + uri);
            }
            Files.createDirectories(path.getParent());
            Path temporary = Files.createTempFile(path.getParent(), "download-", ".tmp");
            try {
                Files.copy(body, temporary, StandardCopyOption.REPLACE_EXISTING);
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
    }
}
