# Maven dependencies and TOML catalogs

`MavenRepoTask` downloads Maven artifacts and returns file products that other tasks can use as inputs. The default repository is Maven Central. You can set the task's `mavenRepo` input to a `MavenRepo(id, url)` for another HTTP or HTTPS repository.

Projects share downloaded release artifacts under `~/.yabuild/cache/maven/<repo-id>/`. Each repository URL gets its own subdirectory so repositories with the same ID can serve different files. YABuild checks cached files before reusing them and downloads missing or damaged entries again. Set the task's `cacheDirectory` input to use another location. Snapshot artifacts use the task's local directory so one project's refresh does not change another project's files.

Run the distribution cache integration test with the wrapper.

```sh
YABUILD_DIST_CACHE_IT=1 ./yabuildw build //extensions:test \
  --test-id '[engine:junit-jupiter]/[class:com.github.kostyasha.yabuild.tasks.maven.DistMavenCacheIT]/[method:buildsTwoDistributionsWithOneRoundOfMavenDownloads(java.nio.file.Path)]'
```

The test runs `//:dist` in two fresh source copies with the same temporary
home. The first build downloads from Maven Central. The second uses a local proxy
that rejects HTTPS connections and verifies that the cached JARs are reused.

A project can keep coordinates in `libs.versions.toml` at its root. The catalog also accepts `gradle/libs.versions.toml` when the root file is absent. Library aliases can use coordinates directly, an inline `module`, or separate `group` and `name` fields. Bundles list library aliases in declaration order.

```toml
[versions]
jackson = "2.18.1"

[libraries]
commons-io = "commons-io:commons-io:2.18.0"
jackson-databind = { module = "com.fasterxml.jackson.core:jackson-databind", version.ref = "jackson" }

[bundles]
json = ["jackson-databind"]
```

## Resolution modes

- `MavenResolution.DIRECT` is the default. The task downloads exactly the declared coordinates. Include every artifact needed on the classpath when using this mode.
- `MavenResolution.TRANSITIVE` treats declared coordinates as direct dependencies and resolves the runtime classpath from Maven POMs, including compile and runtime dependencies. Maven Resolver applies dependency management, exclusions, optional dependencies, and nearest-version conflict resolution. Put a POM-only dependency in the catalog as `group:artifact:version:pom` to use its dependencies on the classpath. The task uses the configured repository for the entire graph and caches POMs alongside the artifact cache.
- `MavenResolution.LOCKED` reads the selected coordinates from an existing `lockFile`. It checks that the declared roots match the file and downloads missing or modified artifacts without resolving POMs. With an unchanged lock and intact outputs, the task reports `UPTODATE`. Plain `-SNAPSHOT` versions still refresh on each build.

To generate or update a lock, set `lockFile` while running the task in `TRANSITIVE` mode. The task writes the file after all downloads succeed. The path is relative to the module and the file contains both the declared roots and the complete resolved coordinate list in classpath order. Check it into source control and switch to `LOCKED` to build from those coordinates. Give each task its own lock path.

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
import com.github.kostyasha.yabuild.tasks.maven.MavenResolution

tasks.register("deps", MavenRepoTask) {
    artifacts = libs.bundle("json") + [libs.library("commons-io")]
    resolution = MavenResolution.TRANSITIVE
    lockFile = "dependencies.lock"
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
import com.github.kostyasha.yabuild.tasks.maven.MavenResolution
import com.github.kostyasha.yabuild.tasks.maven.mavenRepo

val libs = plugins.named("libs", DependencyCatalog::class.java)
tasks {
    mavenRepo("deps") {
        artifacts = libs.bundle("json") + libs.library("commons-io")
        resolution = MavenResolution.TRANSITIVE
        lockFile = "dependencies.lock"
    }
}
```

Use `apply(...).named("dependencies")` to bind the catalog under another name. Run `build //:deps` for a task in the root module. Pass `tasks.named("deps")` in Groovy or `task("deps")` in a Kotlin task block as the input to a downstream task that accepts file products.

All three modes also accept coordinate lists directly. The TOML catalog supports fixed versions and `version.ref` references to string versions.
