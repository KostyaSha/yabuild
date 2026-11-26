import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.project
import com.github.kostyasha.yabuild.plugins.toml.TomlCatalogProjectPlugin

project {
    debug = false
    services {
        apply(TomlCatalogProjectPlugin::class.java).isolation = IsolationMode.CLASSLOADER
    }
    includeModule("groovy")
    includeModule("kotlin")
}
