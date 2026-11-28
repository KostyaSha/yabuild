import com.github.kostyasha.yabuild.plugins.clean.CleanProjectPlugin
import com.github.kostyasha.yabuild.plugins.toml.TomlCatalogProjectPlugin

debug = false
services {
    apply(TomlCatalogProjectPlugin::class.java)
    apply(CleanProjectPlugin::class.java).named("clean")
}
listOf("core", "groovy-dsl", "kotlin-dsl", "test-runner", "tests", "extensions", "idea-plugin").forEach { includeModule(it) }
