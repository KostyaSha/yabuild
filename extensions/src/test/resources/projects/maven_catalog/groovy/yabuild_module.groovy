import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask

tasks.register("deps", MavenRepoTask) {
    artifacts = libs.bundle("examples")
}
