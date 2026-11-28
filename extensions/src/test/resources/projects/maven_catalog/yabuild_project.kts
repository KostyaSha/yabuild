import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.plugins.toml.TomlCatalogProjectPlugin

debug = false
services {
    apply(TomlCatalogProjectPlugin::class.java).isolation = IsolationMode.CLASSLOADER
}
includeModule("groovy")
includeModule("kotlin")
