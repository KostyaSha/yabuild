package com.github.kostyasha.yabuild.tasks.maven;

import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.apache.maven.repository.internal.MavenRepositorySystemUtils;
import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.collection.CollectRequest;
import org.eclipse.aether.collection.DependencyCollectionException;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.LocalRepository;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.aether.repository.RepositoryPolicy;
import org.eclipse.aether.supplier.RepositorySystemSupplier;
import org.eclipse.aether.util.artifact.JavaScopes;
import org.eclipse.aether.util.filter.DependencyFilterUtils;
import org.eclipse.aether.util.graph.visitor.FilteringDependencyVisitor;
import org.eclipse.aether.util.graph.visitor.PreorderNodeListGenerator;
import org.eclipse.aether.util.repository.JreProxySelector;
import org.eclipse.aether.util.repository.SimpleArtifactDescriptorPolicy;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;

final class MavenTransitiveResolver {
    private MavenTransitiveResolver() {}

    static List<MavenArtifact> resolve(List<MavenArtifact> roots, String repoId, URI url, Path metadataCache) {
        var system = new RepositorySystemSupplier().get();
        try {
            var session = MavenRepositorySystemUtils.newSession();
            session.setLocalRepositoryManager(system.newLocalRepositoryManager(session, new LocalRepository(metadataCache.toFile())));
            session.setProxySelector(new JreProxySelector());
            session.setIgnoreArtifactDescriptorRepositories(true);
            session.setArtifactDescriptorPolicy(new SimpleArtifactDescriptorPolicy(false, false));
            session.setSystemProperties(System.getProperties());
            session.setConfigProperty("aether.syncContext.named.factory", "file-lock");
            session.setConfigProperty("aether.syncContext.named.nameMapper", "file-gav");

            var repository = new RemoteRepository.Builder(repoId, "default", url.toASCIIString())
                    .setReleasePolicy(new RepositoryPolicy(true, RepositoryPolicy.UPDATE_POLICY_NEVER,
                            RepositoryPolicy.CHECKSUM_POLICY_WARN))
                    .build();
            repository = new RemoteRepository.Builder(repository)
                    .setProxy(session.getProxySelector().getProxy(repository))
                    .build();
            var dependencies = roots.stream()
                    .map(root -> new Dependency(toArtifact(root), JavaScopes.RUNTIME))
                    .toList();
            var request = new CollectRequest(dependencies, List.of(), List.of(repository));
            var result = system.collectDependencies(session, request);
            var artifacts = new PreorderNodeListGenerator();
            result.getRoot().accept(new FilteringDependencyVisitor(artifacts,
                    DependencyFilterUtils.classpathFilter(JavaScopes.RUNTIME)));
            return artifacts.getArtifacts(true).stream()
                    .filter(artifact -> !"pom".equals(artifact.getExtension()))
                    .map(MavenTransitiveResolver::fromArtifact)
                    .distinct().toList();
        } catch (DependencyCollectionException e) {
            throw new YABuildException("Cannot resolve Maven dependencies from " + url + ": " + e.getMessage(), e);
        } finally {
            system.shutdown();
        }
    }

    static String baseVersion(MavenArtifact artifact) {
        return toArtifact(artifact).getBaseVersion();
    }

    private static Artifact toArtifact(MavenArtifact artifact) {
        return new DefaultArtifact(artifact.groupId, artifact.artifactId, artifact.classifier,
                artifact.packaging, artifact.version);
    }

    private static MavenArtifact fromArtifact(Artifact artifact) {
        String classifier = artifact.getClassifier().isEmpty() ? null : artifact.getClassifier();
        return MavenArtifact.parseLib(new MavenArtifact(artifact.getGroupId(), artifact.getArtifactId(),
                artifact.getVersion(), classifier, artifact.getExtension()).coordinate());
    }
}
