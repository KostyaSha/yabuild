package com.github.kostyasha.yabuild.tasks.maven;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;

public class MavenRepo implements Serializable {
    public static MavenRepo MAVEN_CENTRAL = new MavenRepo("maven-central", "https://repo.maven.apache.org/maven2/");

    @Serial
    private static final long serialVersionUID = 1L;

    private final String id;
    private final String url;

    public MavenRepo(String id, String url) {
        this.id = id;
        this.url = url;
    }

    public String getId() {
        return id;
    }

    public String getUrl() {
        return url;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        MavenRepo mavenRepo = (MavenRepo) o;
        return Objects.equals(id, mavenRepo.id) && Objects.equals(url, mavenRepo.url);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, url);
    }
}
