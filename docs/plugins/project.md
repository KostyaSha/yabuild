# Project plugins

Extend `com.github.kostyasha.yabuild.plugins.project.ProjectPlugin` and
provide a public constructor taking `Project`. YABuild creates one service
instance per registration and invokes `apply(module)` before evaluating each
module's script. Module loading can run in parallel, so synchronize changes
to shared plugin state. A project plugin can register tasks across modules
or expose a shared configuration object through a module plugin.

Register the implementation in `yabuild_project.kts`.

```kotlin
import com.github.kostyasha.yabuild.plugins.clean.CleanProjectPlugin

services { apply(CleanProjectPlugin::class.java).named("clean") }
```

The same registration in `yabuild_project.groovy` uses
`services { apply(CleanProjectPlugin).named("clean") }` with the same plugin
import. The optional `named` value is available to the implementation as
its service name.

## Build lifecycle

Override `buildStarted(BuildPlan)` and `buildFinished(BuildPlan, Throwable?)`
to observe execution. Both callbacks run on the build command's thread.
Check `plan.result` for `FAIL` to handle failed tasks. The optional exception
is present when the plan executor itself throws. YABuild reports callback
exceptions in the build log and preserves the plan result. Included projects
receive callbacks when their tasks participate in the plan.

## Clean

`CleanProjectPlugin` adds a `clean` task to each module and `//:cleanAll` to
the project root. Each `clean` clears its module's `.yabuild` directory.
`//:clean` clears the root directory, which also contains compiled Kotlin
scripts. `//:cleanAll` depends on all module `clean` tasks, including the
root task. Run cleanup in a separate invocation. The next build recreates
the caches.

## TOML dependency catalog

`TomlCatalogProjectPlugin` reads `libs.versions.toml` and exposes the
catalog to every module under the default name `libs`. In Kotlin, read it
with `plugins.named("libs", DependencyCatalog::class.java)`. The plugin uses
the service alias as the catalog name when one is supplied. [Catalog setup and examples](../maven-dependencies.md)
