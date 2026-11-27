import com.github.kostyasha.yabuild.dsl.DependencyCatalog
import com.github.kostyasha.yabuild.tasks.maven.mavenRepo

val libs = plugins.named("libs", DependencyCatalog::class.java)
tasks {
    mavenRepo("deps") {
        artifacts = listOf(libs.library("fixture-three"))
    }
}
