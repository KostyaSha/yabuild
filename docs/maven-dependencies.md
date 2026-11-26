# Maven dependencies and TOML catalogs

`MavenRepoTask` downloads Maven artifacts and returns file products that other tasks can use as inputs. The default repository is Maven Central. You can set the task's `mavenRepo` input to a `MavenRepo(id, url)` for another HTTP or HTTPS repository.

Projects share downloaded release artifacts under `~/.yabuild/cache/maven/<repo-id>/`. Each repository URL gets its own subdirectory so repositories with the same ID can serve different files. YABuild checks cached files before reusing them and downloads missing or damaged entries again. Set the task's `cacheDirectory` input to use another location. Snapshot artifacts use the task's local directory so one project's refresh does not change another project's files.

Run `./mvnw -Pdist-cache-it verify` to check the shared cache end to end. The
integration test runs `//:dist` in two fresh source copies with the same temporary
home. The first build downloads from Maven Central. The second uses a local proxy
that rejects HTTPS connections and verifies that the cached JARs are reused.

A project can keep coordinates in `libs.versions.toml` at its root. The catalog also accepts `gradle/libs.versions.toml` when the root file is absent. Library aliases can use coordinates directly, an inline `module`, or separate `group` and `name` fields. Bundles list library aliases in classpath order.

```toml
[versions]
jackson = "2.18.1"

[libraries]
commons-io = "commons-io:commons-io:2.18.0"
jackson-core = { module = "com.fasterxml.jackson.core:jackson-core", version.ref = "jackson" }
jackson-annotations = { group = "com.fasterxml.jackson.core", name = "jackson-annotations", version.ref = "jackson" }
jackson-databind = { module = "com.fasterxml.jackson.core:jackson-databind", version.ref = "jackson" }

[bundles]
json = ["jackson-core", "jackson-annotations", "jackson-databind"]
```

## Groovy

Enable the catalog once in `yabuild_project.groovy`. The service exposes the same catalog to every module under the default name `libs`.

```groovy
import com.github.kostyasha.yabuild.plugins.toml.TomlCatalogProjectPlugin

services {
    apply(TomlCatalogProjectPlugin)
}
```

In `yabuild_module.groovy`, use `library(alias)` for a single coordinate and `bundle(alias)` for a list.

```groovy
import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask

tasks.register("deps", MavenRepoTask) {
    artifacts = libs.bundle("json") + [libs.library("commons-io")]
}
```

## Kotlin

Enable the same service in `yabuild_project.kts`.

```kotlin
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.project
import com.github.kostyasha.yabuild.plugins.toml.TomlCatalogProjectPlugin

project {
    services {
        apply(TomlCatalogProjectPlugin::class.java)
    }
}
```

Use the typed catalog in `yabuild_module.kts`.

```kotlin
import com.github.kostyasha.yabuild.dsl.DependencyCatalog
import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask

val libs = plugins.named("libs", DependencyCatalog::class.java)
tasks {
    register("deps", MavenRepoTask::class) {
        MavenRepoTask::artifacts setTo (libs.bundle("json") + libs.library("commons-io"))
    }
}
```

Use `apply(...).named("dependencies")` to bind the catalog under another name. Run `build //:deps` for a task in the root module. Pass `tasks.named("deps")` in Groovy or `task("deps")` in a Kotlin task block as the input to a downstream task that accepts file products.

Direct coordinate lists also work without the catalog plugin. The task downloads the listed artifacts, so list any required transitive artifacts in the catalog or bundle. The catalog supports fixed versions and `version.ref` references to string versions.
