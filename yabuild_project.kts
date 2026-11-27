import com.github.kostyasha.yabuild.plugins.toml.TomlCatalogProjectPlugin
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.project

project {
    debug = false
    services { apply(TomlCatalogProjectPlugin::class.java) }
    listOf("core", "groovy-dsl", "kotlin-dsl", "test-runner", "tests", "extensions", "idea-plugin").forEach { includeModule(it) }
}
