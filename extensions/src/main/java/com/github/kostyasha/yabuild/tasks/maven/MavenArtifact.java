package com.github.kostyasha.yabuild.tasks.maven;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;

public class MavenArtifact implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    String groupId;
    String artifactId;
    String version;
    String classifier;
    String packaging = "jar";

    protected MavenArtifact() {
    }

    public MavenArtifact(String groupId, String artifactId,
                         String version,
                         String classifier,
                         String packaging) {
        this.groupId = groupId;
        this.artifactId = artifactId;
        this.version = version;
        this.classifier = classifier;
        this.packaging = packaging;
    }

    public static MavenArtifact parseLib(String str) {
        final String[] split = str.split(":", -1);
        for (String part : split) {
            if (!part.matches("[A-Za-z0-9_.+~-]+") || part.equals(".") || part.equals("..")) {
                throw new IllegalArgumentException("Invalid Maven coordinate: " + str);
            }
        }
        if (!split[0].matches("[A-Za-z0-9_+-]+(?:\\.[A-Za-z0-9_+-]+)*")) {
            throw new IllegalArgumentException("Invalid Maven group in " + str);
        }
        if (split.length == 3) {
            return new MavenArtifact(split[0], split[1], split[2], null, "jar");
        } else if (split.length == 4) {
            return new MavenArtifact(split[0], split[1], split[2], null, split[3]);
        } else if (split.length == 5) {
            return new MavenArtifact(split[0], split[1], split[4], split[3], split[2]);
        } else {
            throw new IllegalArgumentException("Can't match maven coordinates: " + str);
        }
    }

    public String getPath() {
        return path(version);
    }

    String path(String directoryVersion) {
        return groupId.replaceAll("\\.", "/") + "/" +
               artifactId + "/" +
               directoryVersion + "/" +
               getFileName();
    }

    String coordinate() {
        String prefix = groupId + ":" + artifactId + ":";
        if (classifier != null && !classifier.isEmpty()) {
            return prefix + packaging + ":" + classifier + ":" + version;
        }
        return prefix + version + ("jar".equals(packaging) ? "" : ":" + packaging);
    }

    public String getFileName() {
        final StringBuilder str = new StringBuilder();
        str.append(artifactId).append("-").append(version);
        if (classifier!= null) {
            str.append("-").append(classifier);
        }
        str.append(".").append(packaging);
        return str.toString();
    }


    public static class MavenArtifactBuilder {
        MavenArtifact artifact = new MavenArtifact();

        public static MavenArtifactBuilder mavenArtifact() {
            return new MavenArtifactBuilder();
        }

        public MavenArtifactBuilder groupId(String groupId) {
            artifact.groupId = groupId;
            return this;
        }

        public MavenArtifactBuilder artifactId(String artifactId) {
            artifact.artifactId = artifactId;
            return this;
        }

        public MavenArtifactBuilder version(String version) {
            artifact.version = version;
            return this;
        }

        public MavenArtifactBuilder classifier(String classifier) {
            artifact.classifier = classifier;
            return this;
        }

        public MavenArtifactBuilder packaging(String packaging) {
            artifact.packaging = packaging;
            return this;
        }

        public MavenArtifact get() {
            return artifact;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        MavenArtifact that = (MavenArtifact) o;
        return Objects.equals(groupId, that.groupId) && Objects.equals(artifactId, that.artifactId) && Objects.equals(version, that.version) && Objects.equals(classifier, that.classifier) && Objects.equals(packaging, that.packaging);
    }

    @Override
    public int hashCode() {
        return Objects.hash(groupId, artifactId, version, classifier, packaging);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder("MavenArtifact{");
        sb.append("groupId='").append(groupId).append('\'');
        sb.append(", artifactId='").append(artifactId).append('\'');
        sb.append(", version='").append(version).append('\'');
        sb.append(", classifier='").append(classifier).append('\'');
        sb.append(", packaging='").append(packaging).append('\'');
        sb.append('}');
        return sb.toString();
    }
}
