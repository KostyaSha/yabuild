import com.github.kostyasha.yabuild.dsl.DependencyCatalog
import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask

val libs = plugins.named("libs", DependencyCatalog::class.java)
tasks {
    register("deps", MavenRepoTask::class) {
        MavenRepoTask::artifacts setTo listOf(libs.library("fixture-three"))
    }
}
