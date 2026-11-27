package com.github.kostyasha.yabuild.tasks.maven;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.apache.commons.codec.digest.DigestUtils;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

@Task(value = MavenRepoSpec.class, sharedTypes = {MavenRepo.class, MavenResolution.class})
public class MavenRepoTask extends AbstractTask {
    @Input(required = false)
    public MavenRepo mavenRepo = MavenRepo.MAVEN_CENTRAL;

    @Input(required = false)
    public String cacheDirectory = Path.of(System.getProperty("user.home"), Project.CONFIG_DIR_HOME,
            "cache", "maven").toString();

    @Input(required = false)
    public MavenResolution resolution = MavenResolution.DIRECT;

    @Input(required = false)
    public String lockFile;

    @Input
    public List<String> artifacts;

    @Output
    List<Product> out = new ArrayList<>();

    @Override
    public boolean isAlwaysRun() {
        return lockFile != null || resolution == MavenResolution.LOCKED;
    }

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        var direct = new LinkedHashSet<>(artifacts).stream().map(MavenArtifact::parseLib).toList();
        var client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(60))
                .build();
        var downloads = new ArrayList<Product>();
        String repoId = mavenRepo.getId();
        if (repoId == null || !repoId.matches("[A-Za-z0-9_.-]+") || repoId.equals(".") || repoId.equals("..")) {
            throw new YABuildException("Invalid Maven repository ID: " + repoId);
        }
        String url = mavenRepo.getUrl();
        URI repository = URI.create(url.endsWith("/") ? url : url + "/").normalize();
        // The same ID can be configured with different repository URLs in different projects.
        Path repositoryCache = getModule().dir("").toPath().resolve(cacheDirectory).toAbsolutePath().normalize()
                .resolve(repoId).resolve(DigestUtils.sha256Hex(repository.toASCIIString()));
        Path lock = lockFile == null ? null
                : getModule().dir("").toPath().resolve(lockFile).toAbsolutePath().normalize();
        if (resolution == MavenResolution.DIRECT && lock != null) {
            throw new YABuildException("Configure TRANSITIVE resolution to generate a Maven dependency lock");
        }
        List<MavenArtifact> coordinates;
        try {
            coordinates = switch (resolution) {
                case DIRECT -> direct;
                case TRANSITIVE -> MavenTransitiveResolver.resolve(direct, repoId, repository,
                        repositoryCache.resolve(".resolver"));
                case LOCKED -> {
                    if (lock == null || !Files.isRegularFile(lock)) {
                        throw new YABuildException("LOCKED Maven resolution requires an existing lockFile."
                                + " Run the task in TRANSITIVE mode to create it.");
                    }
                    yield MavenDependencyLock.read(lock, direct);
                }
            };
        } catch (IOException e) {
            throw new YABuildException("Cannot read Maven dependency lock " + lock, e);
        }

        for (MavenArtifact artifact : coordinates) {
            try {
                String baseVersion = resolution == MavenResolution.DIRECT ? artifact.version
                        : MavenTransitiveResolver.baseVersion(artifact);
                URI uri = repository.resolve(artifact.path(baseVersion));
                if (baseVersion.endsWith("-SNAPSHOT")) {
                    Path path = dir("tmp").toPath().resolve(artifact.getPath());
                    download(client, uri, path);
                    downloads.add(Product.newProduct(path.toFile()).fingerprint());
                } else {
                    Path path = repositoryCache.resolve(artifact.getPath());
                    Path metadata = repositoryCache.resolve(".metadata").resolve(artifact.getPath());
                    downloads.add(cachedArtifact(client, uri, path, metadata));
                }
            } catch (IOException e) {
                throw new YABuildException("Cannot download " + artifact.getPath() + " from " + mavenRepo.getUrl(), e);
            }
        }
        if (resolution == MavenResolution.TRANSITIVE && lock != null) {
            try {
                MavenDependencyLock.write(lock, direct, coordinates);
            } catch (IOException e) {
                throw new YABuildException("Cannot write Maven dependency lock " + lock, e);
            }
        }
        out = downloads;
        out.forEach(this::logln);
    }

    private Product cachedArtifact(HttpClient client, URI uri, Path path, Path metadata)
            throws IOException, InterruptedException {
        Files.createDirectories(metadata.getParent());
        Path checksum = metadata.resolveSibling(metadata.getFileName() + ".sha1");
        Path lockFile = metadata.resolveSibling(metadata.getFileName() + ".lock");
        try (var channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            while (true) {
                try (var lock = channel.tryLock()) {
                    if (lock != null) {
                        if (Files.isRegularFile(path) && Files.isRegularFile(checksum)) {
                            var cached = Product.newProduct(path.toFile()).fingerprint();
                            if (cached.getDigestHex().equals(Files.readString(checksum))) {
                                return cached;
                            }
                        }
                        download(client, uri, path);
                        var downloaded = Product.newProduct(path.toFile()).fingerprint();
                        Files.writeString(checksum, downloaded.getDigestHex());
                        return downloaded;
                    }
                } catch (OverlappingFileLockException ignored) {
                    // Another task in this JVM holds the lock, possibly in another class loader.
                }
                Thread.sleep(50);
            }
        }
    }

    private void download(HttpClient client, URI uri, Path path)
            throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60)).GET().build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (var body = response.body()) {
            if (response.statusCode() != 200) {
                throw new YABuildException("Maven repository returned HTTP " + response.statusCode() + " for " + uri);
            }
            Files.createDirectories(path.getParent());
            Path temporary = Files.createTempFile(path.getParent(), "download-", ".tmp");
            try {
                if (Files.copy(body, temporary, StandardCopyOption.REPLACE_EXISTING) == 0) {
                    throw new IOException("Empty Maven artifact " + uri);
                }
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
    }
}
