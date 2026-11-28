import com.github.kostyasha.yabuild.plugins.clean.CleanProjectPlugin

services { apply(CleanProjectPlugin::class.java).named("clean") }
includeModule("first")
includeModule("second")
