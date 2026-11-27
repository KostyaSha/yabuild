# Getting started

Use JDK 17 or later and run these commands from the repository root.

```sh
./mvnw -DskipTests package
cli=extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar
example=extensions/src/test/resources/projects/arg_to_desktop
java -jar "$cli" list -p "$example"
java -jar "$cli" build -p "$example" //:task
```

The example runs three tasks in dependency order. The first returns a string, the second receives it as an input and passes it on, and the third prints it.

```text
Execution order:
 -> //:out
 -> //:input-output
 -> //:task
```

Without `-p`, the CLI uses the current directory as the project root. See the [project structure and DSL examples](readme.md) for scripts you can use in your own build.

## Create or update the wrapper

Run `wrapper` once with an existing YABuild distribution. Run it again with
another distribution to update the wrapper.

```sh
java -jar "$cli" wrapper --distribution "$cli"
./yabuildw list
```

For a shared project, use a published HTTPS distribution and its SHA-256.
Commit `yabuildw`, `yabuildw.cmd`, and both files under `yabuild/wrapper/`.

```sh
java -jar "$cli" wrapper --distribution https://builds.example.org/yabuild.jar \
  --sha256 "$release_sha256"
```

Use `-p` to generate the wrapper in another project. A local distribution
records an absolute path to the JAR and computes its SHA-256 automatically.
The wrapper requires JDK 17 or later and verifies the JAR in the user cache.
It resolves the distribution on first use and runs from the project root.
Use `yabuildw.cmd` on Windows. Set `YABUILD_CLASSPATH` to add plugin JARs,
separated by `:` on Unix and `;` on Windows.

## Inspect a task graph

Run `graph` with the full path of a task.

```sh
java -jar "$cli" graph //:dist
java -jar "$cli" graph -p "$example" //:task
```

The tree shows full task paths and marks dependencies used by multiple tasks in
the selected graph as `[shared]`. A shared dependency's subtree appears under
its first occurrence. The command loads project configuration and prints the
graph without executing the selected build plan. Configuration can still build
task implementation JARs needed by [`registerFromJar`](classloading.md#registering-a-task-from-a-project-built-jar).

## Configuration modules

The CLI distribution includes both configuration providers. `groovy-dsl` reads
`yabuild_project.groovy` and `yabuild_module.groovy`. `kotlin-dsl` reads
`yabuild_project.kts` and `yabuild_module.kts`. Projects can include modules
that use either DSL. Embedded applications can depend on `core` and add the
configuration providers they use.

## Build YABuild with YABuild

Package the launcher with Maven, then build the distribution.

```sh
./mvnw -DskipTests package
java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build //:dist
```

YABuild reads the direct dependencies in `libs.versions.toml` and downloads
the versions pinned in `runtime-deps.lock` and `test-deps.lock`. Later builds
reuse the [shared Maven cache](maven-dependencies.md).

The distribution build compiles the Java and Kotlin modules, runs both JUnit
test suites, and writes the runnable `yabuild.jar`, module JARs, and
`yabuild-docs.zip` to `target/yabuild/dist/`. You can also build `//core:jar`,
`//:test`, or `//:docs` with the same launcher.

### Refresh dependency locks

Keep the TOML catalog and POM versions in sync when changing build dependencies.
Run the update task to resolve the current catalog and refresh both lock files.

```sh
java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build //:update-dependency-locks
```

Use `//:update-runtime-deps-lock` or `//:update-test-deps-lock` to refresh one file.
