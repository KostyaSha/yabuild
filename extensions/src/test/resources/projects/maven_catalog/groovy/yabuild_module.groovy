import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask

tasks.register("deps", MavenRepoTask) {
    artifacts = libs.bundle("examples")
}

def coordinate = libs.library("fixture-three")
tasks.registerScripted("coordinates") { [coordinate] }
tasks.register("depsFromTask", MavenRepoTask) {
    artifacts = tasks.named("coordinates")
}
