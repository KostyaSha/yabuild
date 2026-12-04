

## Project structure

Project consists from modules, where tasks are defined or modified.
The most minimalistic project may have only one file with module:

```
javac/
├── yabuild_module.groovy
└── src
    └── main
        └── java
            └── HelloWorld.java
```

For multi-module project you need create `yabuild_project.groovy` file and include all required modules:

```
multiproject/
├── yabuild_module.groovy
├── yabuild_project.groovy
├── module1
│   └── yabuild_module.groovy
└── module2
    └── yabuild_module.groovy
```

```groovy
package projects.multiproject

includeModule('module1')
includeModule('module2')

```
Note: root module automatically included even if it is not defined.

For module defintion see [modules](modules/readme.md) page.

See [plugins](plugins/readme.md) for the project, module, and command
extension APIs.

## Included projects

Use `includeProject("vendor/library", "lib")` in a Kotlin or Groovy project
script to include a build at `//lib`. The directory can be relative to the
including project or absolute. If the second argument is omitted, the directory
name becomes the mount name. Each project evaluates its own configuration and
provides its own project plugins. A project can include other projects.

The CLI and tasks in the outer project can address `//lib:jar` or
`//lib/api:jar`. Inside the included project, a reference such as `//api:jar`
starts from that project's root. This lets the same scripts run standalone.
For example, from the including project, use `./yabuildw build //lib:jar`.

## YAML parameter profiles

Keep build parameters in a separate YAML file and load a named profile from
your build script. For example, a module can define `parameters.yaml`:

```yaml
base:
  outputName: application.jar
  release: "17"
development:
  extends: base
  outputName: development.jar
```

In `yabuild_module.kts`, use the resulting values as ordinary task inputs:

```kotlin
import com.github.kostyasha.yabuild.plugins.yaml_config.ConfigurationUtils.readProfile
import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

val parameters = readProfile(file("parameters.yaml"), "development")
tasks {
    jvmJar("app") {
        source = "src/main/java"
        jarName = parameters.getValue("outputName") as String
        release = parameters.getValue("release") as String
    }
}
```

`readProfile(file, name)` is also available to Groovy and Java. Profile
inheritance merges nested mappings, and a profile can list multiple parents
in `extends`. Later parents take precedence. Use `#include "common.yaml"`
to share parameter definitions between files. Each including file can
override definitions from its includes.

## YAML build descriptions

Use `yabuild_project.yaml` and `yabuild_module.yaml` with the YAML provider from
the extensions module. The `.yml` suffix also works. A project and its
modules can use different configuration languages.

```yaml
debug: false
includeModules: [app]
includeProjects:
  lib: vendor/library
```

In the module configuration, map each task name to its `type` and inputs.
Use a unique built-in task class name or a fully qualified class name. Task
settings also accept `depends`, `description`, and `group`.

```yaml
tasks:
  write:
    type: TextTask
    inputs:
      text: Hello from YAML
      fileName: hello.txt
  copy:
    type: SyncTask
    inputs:
      from: [!task write]
      to: !dir target/copied
```

`!task` passes a task reference and adds its dependency. `!dir` creates a
directory input and `!files` collects products from a directory. Both directory
paths are relative to the module. An include comment such as
`#include "common.yaml"` loads settings from a file next to the file containing
that comment before evaluating the current file.

The project-level `services` map accepts service names and fully qualified
project plugin classes. A module-level `sourceScopes` map accepts scope names
with `java`, `kotlin`, and `resources` lists. The optional `kind` is `main`
or `test`, defaulting to `test` for the scope named `test` and `main` otherwise.

## Feature flags

Feature flags apply to all projects in the same JVM. Set
`-Dyabuild.feature.<name>=true` or `false` to override a flag's default.
Plugins can define their own `FeatureFlag(name, enabledByDefault)` and read it
with `Features.isEnabled(flag)` from `com.github.kostyasha.yabuild.api`.

By default, YABuild reuses a saved checksum when the file's exact modification
time and size match. To check the file contents even when both match, enable
`ignoreMatchingMtime`.

```sh
JDK_JAVA_OPTIONS=-Dyabuild.feature.ignoreMatchingMtime=true ./yabuildw build //core:jar
```

## Kotlin configuration

With `kotlin-dsl` on the runtime classpath, configure the project directly in `yabuild_project.kts`.

```kotlin
debug = false
includeModule("app")
```

Declare tasks directly in `app/yabuild_module.kts`. The script already has the module DSL in scope, including `tasks`, `include`, and `description`.

```kotlin
import com.github.kostyasha.yabuild.tasks.EmptyTask

tasks {
    register("prepare", EmptyTask::class)
    register("build", EmptyTask::class) {
        depends("prepare")
    }
}
```

Run the pipeline with `build //app:build`. When both DSL modules are installed, each included module can use its own configuration language.

YABuild stores compiled Kotlin configuration scripts in the project's
`.yabuild/kotlin-scripts` directory. It reuses the bytecode when the script
and its compilation inputs match, and evaluates the script on every project
load so that configuration can read current files and environment settings.

YABuild uses this layout for the IntelliJ plugin. The root includes
`idea-plugin`, its tasks live in `idea-plugin/yabuild_module.kts`, and
`./yabuildw build //idea-plugin:dist` selects its package task from the root.
Set the SDK path as shown in the [IDEA build instructions](intellij.md#build-the-zip).

## Module source scopes

Declare source and resource directories once in `yabuild_module.kts`.
Paths are relative to the module. Java and Kotlin directories are separate
inputs. Additional scopes can use the production or test layout.

```kotlin
import com.github.kostyasha.yabuild.api.module.SourceScopeKind
import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

sourceScopes {
    main {
        java("src/main/java")
        kotlin("src/main/kotlin")
        resources("src/main/resources")
    }
    test {
        java("src/test/java")
        resources("src/test/resources")
    }
    scope("integrationTest", SourceScopeKind.TEST) {
        kotlin("src/integrationTest/kotlin")
        resources("src/integrationTest/resources")
    }
}

tasks {
    jvmJar("library") {
        fromScope("main")
        kotlinCompilerClasspathFile = "compiler.classpath"
        classpathFile = "compile.classpath"
    }
}
```

The same `sourceScopes` blocks work in Groovy. `fromScope` selects one scope
by name. A `jvmJar` can override that scope's sources or resources explicitly.
The `jar` task adds the selected resources to its JAR and uses the source
directories for its companion source JAR.

## Java module plugin

See [Java module plugin](plugins/module.md#java-module-plugin) for the module tasks and their configuration.

## JVM JAR tasks

`JvmJarTask` and `FatJarTask` are available in the extensions module and the
runnable distribution. Kotlin scripts can register them using `jvmJar` and
`fatJar`.

```kotlin
import com.github.kostyasha.yabuild.tasks.jvm.fatJar
import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

tasks {
    jvmJar("library") {
        source = "src/main/java"
        release = "17"
    }
    jvmJar("mixed") {
        sources(listOf("src/main/java", "src/main/kotlin"))
        kotlinCompilerClasspathFile = "compiler.classpath"
        classpathFile = "compile.classpath"
    }
    fatJar("bundle") {
        depends("library")
        moduleJars = listOf("library")
        jarName = "bundle.jar"
    }
}
```

For `registerFromJar`, the task class is selected by name at configuration
time. Pass inputs by name with `inputs = mapOf("inputName" to value)`.

`JvmJarTask` compiles Java, Kotlin, or mixed sources and packages the classes
with resources. Use `source` for a single source file or directory, or
`sources(listOf(...))` to set the complete list. Configure
`resources` with directories whose contents go at the root of the JAR.
Set `manifestClasspath = listOf("lib/runtime.jar")` to append runtime
dependency paths to the manifest's `Class-Path` attribute. These paths are
relative to the generated JAR and must match the layout you distribute.
Existing manifest attributes are preserved.
Use `classpath` for library paths, `classpathFile` for a platform-separated
classpath file, or `moduleJars` for one or more JARs produced by each named task.
Declare the tasks in `moduleJars` with `depends` as well.

Kotlin compilation takes compiler JARs from `kotlinCompilerClasspath`,
`kotlinCompilerClasspathFile`, or tasks listed in `kotlinCompilerJars`. Add the
compiler tasks to `depends` as well. Set `release` to the target Java release
as a string. It defaults to `"17"`. Use `javaHome`, `javaOptions`, and
`kotlinOptions` to select the JDK and pass compiler arguments.

`FatJarTask` merges JARs from `moduleJars`, `archives`, or `classpathFile`.
It saves the resolved JAR paths, fingerprints, and merge order for incremental
builds. Declare producers listed in `moduleJars` with `depends`.
Set `jarName` for the output filename, `mainClass` for a runnable JAR, and
`manifestAttributes` for additional manifest entries. Both tasks resolve
relative input paths from the module directory.

## ZIP archives and file synchronization

Use `zip` to package file products and `sync` to copy file products to a
module-relative directory. In Kotlin, these specs accept the usual task
inputs, including product builders and lists of task references.

```kotlin
import com.github.kostyasha.yabuild.tasks.java.sync
import com.github.kostyasha.yabuild.tasks.zip

tasks {
    zip("docs") {
        from = productsBuilder().includeDir("docs")
        name = "documentation"
    }
    sync("dist") {
        from = listOf(task("docs"))
        to = dir("target/dist")
    }
}
```

The task reference in `from` makes `dist` depend on `docs`. The destination
receives `documentation.zip`. File products declared in `from` are
fingerprinted when the task checks its inputs during a build.

## JUnit tests

`JUnitTask` compiles Java and Kotlin test sources and runs the tests in a
separate JVM. It uses the module's `test` source scope by default and makes
that scope's resources available on the test classpath. If the scope is
absent, it uses `src/test/java`, `src/test/kotlin`, and `src/test/resources`.

Include `junit-platform-launcher` and a test engine such as
`junit-jupiter-engine` in the task's classpath.
For example, `//:test-deps` can be a Maven download task that supplies those
artifacts.

```kotlin
import com.github.kostyasha.yabuild.tasks.jvm.junit

tasks {
    junit("test") {
        moduleJars = listOf("jar", "//:test-deps")
        depends(moduleJars)
        forks = "4"
        reuseForks = true
    }
}
```

The task fails the build if a test fails or no tests are discovered. Test
output, failures and the summary appear in the task log. `forks` is a positive
integer string and defaults to `"1"`. By default, each fork runs its assigned
group of classes in one JVM. With `reuseForks = false`, each test class gets
a fresh JVM and `forks` still limits how many run at once. Nested tests stay
with their outer class. Test engines whose discovery plans cannot be split by
class run as a unit. Forks share the module's working directory.

The optional `parallelism` input sets the JUnit Jupiter pool size within each
test JVM. When it is omitted, Jupiter uses the suite's JUnit configuration.
`--jobs` controls parallel YABuild tasks independently.

JUnit tasks report `UPTODATE` when their inputs match the last successful
full run. Changes to test sources or compiled classes, resources, classpath
contents, or test settings run the entire suite. Use `--always-run //:test` to
force a full run, for example if the tests depend on external state.

The [test-runner module](../test-runner/README.md) provides the forked process
runner and JUnit adapter as a separate library.
