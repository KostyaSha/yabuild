package com.github.kostyasha.yabuild.tasks.maven;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.apache.commons.codec.digest.DigestUtils;

import java.io.IOException;
import java.io.Serial;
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

    @Input
    private final LockedInputs lockedInputs = new LockedInputs(this);

    @Output
    List<Product> out = new ArrayList<>();

    @Override
    public boolean isAlwaysRun() {
        if (resolution == MavenResolution.LOCKED) {
            // A timestamped version is fixed, but a plain -SNAPSHOT can still change remotely.
            return lockedInputs.coordinates.stream().anyMatch(artifact -> artifact.version.endsWith("-SNAPSHOT"));
        }
        return lockFile != null;
    }

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        String repoId = mavenRepo.getId();
        if (repoId == null || !repoId.matches("[A-Za-z0-9_.-]+") || repoId.equals(".") || repoId.equals("..")) {
            throw new YABuildException("Invalid Maven repository ID: " + repoId);
        }
        String url = mavenRepo.getUrl();
        URI repository = URI.create(url.endsWith("/") ? url : url + "/").normalize();
        // The same ID can be configured with different repository URLs in different projects.
        Path repositoryCache = getModule().dir("").toPath().resolve(cacheDirectory).toAbsolutePath().normalize()
                .resolve(repoId).resolve(DigestUtils.sha256Hex(repository.toASCIIString()));
        Path lock = lockPath();
        if (resolution == MavenResolution.DIRECT && lock != null) {
            throw new YABuildException("Configure TRANSITIVE resolution to generate a Maven dependency lock");
        }
        List<MavenArtifact> direct = resolution == MavenResolution.LOCKED ? List.of() : directArtifacts();
        var coordinates = switch (resolution) {
            case DIRECT -> direct;
            case TRANSITIVE -> MavenTransitiveResolver.resolve(direct, repoId, repository,
                    repositoryCache.resolve(".resolver"));
            case LOCKED -> lockedInputs.coordinates;
        };

        var client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(60))
                .build();
        var products = dependencyProducts(coordinates, repositoryCache);
        for (int i = 0; i < coordinates.size(); i++) {
            MavenArtifact artifact = coordinates.get(i);
            Product product = products.get(i);
            try {
                String baseVersion = baseVersion(artifact);
                URI uri = repository.resolve(artifact.path(baseVersion));
                Path path = product.getSrcFile().toPath();
                if (baseVersion.endsWith("-SNAPSHOT")) {
                    download(client, uri, path);
                    product.fingerprint();
                } else {
                    Path metadata = repositoryCache.resolve(".metadata").resolve(artifact.getPath());
                    cacheArtifact(client, uri, product, metadata);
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
        out = products;
        out.forEach(this::logln);
    }

    private List<Product> dependencyProducts(List<MavenArtifact> coordinates, Path repositoryCache) {
        Path temporary = dir("tmp").toPath();
        var products = new ArrayList<Product>(coordinates.size());
        for (MavenArtifact artifact : coordinates) {
            Path destination = baseVersion(artifact).endsWith("-SNAPSHOT") ? temporary : repositoryCache;
            Path file = destination.resolve(artifact.getPath());
            products.add(Product.newProduct(file.toFile(), artifact.getFileName()));
        }
        return products;
    }

    private String baseVersion(MavenArtifact artifact) {
        return resolution == MavenResolution.DIRECT ? artifact.version : MavenTransitiveResolver.baseVersion(artifact);
    }

    private List<MavenArtifact> directArtifacts() {
        return new LinkedHashSet<>(artifacts).stream().map(MavenArtifact::parseLib).toList();
    }

    private Path lockPath() {
        return lockFile == null ? null
                : getModule().dir("").toPath().resolve(lockFile).toAbsolutePath().normalize();
    }

    private static final class LockedInputs extends ProductsProvider {
        @Serial
        private static final long serialVersionUID = 1L;

        private final transient MavenRepoTask owner;
        private transient List<MavenArtifact> coordinates = List.of();

        LockedInputs(MavenRepoTask owner) {
            super(owner, List.of());
            this.owner = owner;
        }

        @Override
        public synchronized ProductsProvider build() {
            if (owner.resolution != MavenResolution.LOCKED) {
                products = List.of();
                coordinates = List.of();
                return this;
            }
            Path lock = owner.lockPath();
            if (lock == null || !Files.isRegularFile(lock)) {
                throw new YABuildException("LOCKED Maven resolution requires an existing lockFile."
                        + " Run the task in TRANSITIVE mode to create it.");
            }
            try {
                byte[] contents = Files.readAllBytes(lock);
                coordinates = MavenDependencyLock.read(lock, contents, owner.directArtifacts());
                var lockProduct = Product.newProduct(lock.toFile(), lock.getFileName().toString());
                products = List.of(lockProduct.setDigest(DigestUtils.sha1(contents)));
                return this;
            } catch (IOException e) {
                throw new YABuildException("Cannot read Maven dependency lock " + lock, e);
            }
        }

        @Serial
        private Object writeReplace() {
            return new ProductsProvider(owner, products);
        }
    }

    private void cacheArtifact(HttpClient client, URI uri, Product product, Path metadata)
            throws IOException, InterruptedException {
        Path path = product.getSrcFile().toPath();
        Files.createDirectories(metadata.getParent());
        Path checksum = metadata.resolveSibling(metadata.getFileName() + ".sha1");
        Path lockFile = metadata.resolveSibling(metadata.getFileName() + ".lock");
        try (var channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            while (true) {
                try (var lock = channel.tryLock()) {
                    if (lock != null) {
                        if (Files.isRegularFile(path) && Files.isRegularFile(checksum)) {
                            product.fingerprint();
                            if (product.getDigestHex().equals(Files.readString(checksum))) {
                                return;
                            }
                        }
                        download(client, uri, path);
                        product.fingerprint();
                        Files.writeString(checksum, product.getDigestHex());
                        return;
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
