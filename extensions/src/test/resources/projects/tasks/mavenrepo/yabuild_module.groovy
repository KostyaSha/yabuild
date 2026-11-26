package projects.tasks.mavenrepo

import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask

tasks.register("maven_repo", MavenRepoTask) {
    artifacts = Arrays.asList(
            'commons-io:commons-io:2.18.0'
    )
}
