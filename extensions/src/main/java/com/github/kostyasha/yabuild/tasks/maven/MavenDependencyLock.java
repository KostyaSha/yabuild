package com.github.kostyasha.yabuild.tasks.maven;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

record MavenDependencyLock(int format, List<String> roots, List<String> artifacts) {
    private static final ObjectMapper JSON = new ObjectMapper();

    static List<MavenArtifact> read(Path path, byte[] contents, List<MavenArtifact> direct) throws IOException {
        var lock = JSON.readValue(contents, MavenDependencyLock.class);
        if (lock == null || lock.format != 1 || lock.roots == null || lock.artifacts == null
                || lock.artifacts.stream().anyMatch(coordinate -> coordinate == null)) {
            throw new YABuildException("Unsupported Maven dependency lock: " + path);
        }
        if (!coordinates(direct).equals(lock.roots)) {
            throw new YABuildException("Maven dependency lock is out of date: " + path
                    + ". Run the task in TRANSITIVE mode to update it.");
        }
        return lock.artifacts.stream().map(MavenArtifact::parseLib).distinct().toList();
    }

    static void write(Path path, List<MavenArtifact> direct, List<MavenArtifact> resolved) throws IOException {
        var lock = new MavenDependencyLock(1, coordinates(direct), coordinates(resolved));
        String content = JSON.writerWithDefaultPrettyPrinter().writeValueAsString(lock) + "\n";
        if (Files.isRegularFile(path) && content.equals(Files.readString(path))) {
            return;
        }
        Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(path.getParent(), ".maven-lock-", ".tmp");
        try {
            Files.writeString(temporary, content);
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static List<String> coordinates(List<MavenArtifact> artifacts) {
        return artifacts.stream().map(MavenArtifact::coordinate).toList();
    }
}
