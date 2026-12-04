# Getting started

Use JDK 17 or later and run these commands from the repository root.

```sh
example=extensions/src/test/resources/projects/arg_to_desktop
./yabuildw list -p "$example"
./yabuildw build -p "$example" //:task
```

The example runs three tasks in dependency order. The first returns a string, the second receives it as an input and passes it on, and the third prints it.

```text
Execution order:
 -> //:out
 -> //:input-output
 -> //:task
```

Without `-p`, the CLI uses the current directory as the project root. See the [project structure and DSL examples](readme.md) for scripts you can use in your own build.

## Override a task input

Pass `--input //module:task.field=value` to override an input for the current
build. Repeat the option for multiple inputs. The task must be in the build plan,
and the field must be a writable `@Input`. Supported inputs include strings,
string providers, booleans, numbers, and enum constants. The effective value
participates in the task's normal up-to-date checks.

```sh
./yabuildw build --input '//tests:test.selectedTest=[engine:junit-jupiter]/[class:com.github.kostyasha.yabuild.projects.IncludeTest]/[method:includeTest(java.nio.file.Path)]' //tests:test
```

## Create or update the wrapper

Run `wrapper` once with an existing YABuild distribution. Run it again with
another distribution to update the wrapper. For the local example below, first
[build the distribution ZIP](#build-yabuild-with-yabuild).

```sh
./yabuildw wrapper --distribution "target/yabuild/dist/yabuild-$(cat VERSION)-bin.zip"
./yabuildw list
```

For a shared project, use a published HTTPS distribution and its SHA-256.
Commit `yabuildw`, `yabuildw.cmd`, and both files under `yabuild/wrapper/`.

```sh
release_url=https://github.com/KostyaSha/yabuild/releases/download/v0.1.1/yabuild-0.1.1-bin.zip
release_sha256=$(curl -fsSL "$release_url.sha256" | awk '{print $1}')
./yabuildw wrapper --distribution "$release_url" --sha256 "$release_sha256"
```

Use `-p` to generate the wrapper in another project. A local distribution
records an absolute path to the archive and computes its SHA-256 automatically.
The wrapper requires JDK 17 or later. It verifies the ZIP before extracting
it into the user cache and runs YABuild from the project root. URLs for ZIP
distributions must end in `.zip` before any query parameters. Existing
wrapper configurations with a runnable JAR are still supported.
Use `yabuildw.cmd` on Windows. Set `YABUILD_CLASSPATH` to add plugin JARs,
separated by `:` on Unix and `;` on Windows.

## Inspect a task graph

Run `graph` with the full path of a task.

```sh
./yabuildw graph //:dist
./yabuildw graph -p "$example" //:task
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

In a fresh checkout, the wrapper downloads the pinned YABuild 0.1.1
distribution, which supports top-level Kotlin project configuration.

```sh
./yabuildw build //:dist
```

YABuild reads the direct dependencies in `libs.versions.toml` and downloads
the versions pinned in `runtime-deps.lock` and `test-deps.lock`. Later builds
reuse the [shared Maven cache](maven-dependencies.md).

The distribution build compiles the Java and Kotlin modules, runs both JUnit
test suites, and writes `yabuild-<version>-bin.zip`, its SHA-256 file,
`yabuild-docs.zip`, and `yabuild-<version>-sources.zip` to `target/yabuild/dist/`.
The binary ZIP includes launchers under `yabuild/bin/` and runtime JARs under
`yabuild/lib/`. Publish the source and documentation archives alongside the
binary ZIP so IntelliJ IDEA can download them for that version.

```sh
archive="yabuild-$(cat VERSION)-bin.zip"
cd target/yabuild/dist
shasum -a 256 -c "$archive.sha256"
unzip "$archive"
./yabuild/bin/yabuild --help
```

On Windows, use `yabuild\bin\yabuild.cmd`. Use `//:fatJar` to build the
standalone JAR separately.

Use a separate invocation to clean project state.

```sh
./yabuildw build //core:clean
./yabuildw build //:cleanAll
```

See the [clean project plugin](plugins/project.md#clean) for the cleanup
scope and setup in other projects.

### Refresh dependency locks

Keep the TOML catalog and POM versions in sync when changing build dependencies.
Run the update task to resolve the current catalog and refresh both lock files.

```sh
./yabuildw build //:update-dependency-locks
```

Use `//:update-runtime-deps-lock` or `//:update-test-deps-lock` to refresh one file.
