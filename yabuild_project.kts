import com.github.kostyasha.yabuild.plugins.toml.TomlCatalogProjectPlugin
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.project
import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin

project {
    debug = false
    services {
        apply(TomlCatalogProjectPlugin::class.java)
        // A bootstrap CLI from an older release can still build the updated distribution.
        val clean = try {
            Class.forName("com.github.kostyasha.yabuild.plugins.clean.CleanProjectPlugin")
                .asSubclass(ProjectPlugin::class.java)
        } catch (_: ClassNotFoundException) {
            null
        }
        clean?.let { apply(it).named("clean") }
    }
    listOf("core", "groovy-dsl", "kotlin-dsl", "test-runner", "tests", "extensions", "idea-plugin").forEach { includeModule(it) }
}
