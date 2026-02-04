package com.github.kostyasha.yabuild.tasks.maven;

import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.dsl.TaskSpec;

import java.util.ArrayList;
import java.util.List;

public class MavenDepsTaskSpec extends TaskSpec {
    public MavenDepsTaskSpec(TaskInstance taskInstance) {
        super(taskInstance);
    }

    List<MavenArtifact> artifactsList = new ArrayList<>();

    public void lib(String groupId, String artifactId, String version, String packaging) {
        final MavenArtifact mavenArtifact = new MavenArtifact.MavenArtifactBuilder()
                .artifactId(artifactId)
                .groupId(groupId)
                .version(version)
                .packaging(packaging)
                .get();
        artifactsList.add(mavenArtifact);
    }

    public void jar(String groupId, String artifactId, String version) {
        final MavenArtifact mavenArtifact = new MavenArtifact.MavenArtifactBuilder()
                .artifactId(artifactId)
                .groupId(groupId)
                .version(version)
                .packaging("jar")
                .get();
        artifactsList.add(mavenArtifact);
    }

    public void jar(String lib) {
        artifactsList.add(MavenArtifact.parseLib(lib));
    }

    @Override
    public void postBind() {
        otherProperties.put("artifacts", artifactsList);
    }
}
