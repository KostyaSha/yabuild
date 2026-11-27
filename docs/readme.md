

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

## Kotlin configuration

With `kotlin-dsl` on the runtime classpath, a project can include modules in `yabuild_project.kts`.

```kotlin
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.project

project {
    includeModule("app")
}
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

Use `plugins.apply("java")` to apply the Java plugin with its defaults. In Kotlin,
use `applyJava` to apply and configure it with typed inputs:

~~~kotlin
import com.github.kostyasha.yabuild.tasks.jvm.applyJava

plugins.applyJava {
    javac.release = "17"
    jar.jarName = "library.jar"
}
~~~

~~~groovy
def javaPlugin = plugins.apply('java')
javaPlugin.javac.release = '17'
javaPlugin.jar.jarName = 'library.jar'
~~~

| Task | Depends on | Output |
| --- | --- | --- |
| `javac` | Configured compilation dependencies | Compiled Java and Kotlin classes |
| `resources` | | Staged resources |
| `jar` | `javac`, `resources` | JAR containing the classes and resources |
| `testJavac` | `javac` | Compiled Java and Kotlin test classes |
| `testResources` | | Staged test resources |
| `test` | `testJavac`, `testResources`, `resources` | JUnit Platform test results |
| `build` | `jar`, `test` | JAR and test results |
| `docs` | `javac` | Javadoc for Java sources |
| `signJar` | `jar` | A separate signed JAR |

The plugin uses the module's `main` source scope or the conventional
`src/main/java`, `src/main/kotlin`, and `src/main/resources` directories.
For Kotlin compilation, set `javac.kotlinCompilerClasspath` or
`javac.kotlinCompilerClasspathFile` and include the Kotlin libraries on the
compile classpath. Configure dependencies on other modules with
`javac.depends(...)` and `javac.moduleJars`.

Run `//module:jar` to package production classes and resources, `//module:test`
to run the tests against the production classes, or `//module:build` to do both.
The test branch uses the module's `test` scope or the conventional
`src/test/java`, `src/test/kotlin`, and `src/test/resources` directories.
Set `testJavac.classpath`, `testJavac.classpathFile`, or `testJavac.moduleJars`
to add the JUnit Platform Launcher, the test engine, and any other
test dependencies. Add task-produced libraries to `testJavac.depends(...)`.
Production libraries are also available to tests. Modules with no compiled
test classes skip the JUnit launch. Set `test.forks = "4"` inside
`plugins.applyJava { ... }` to distribute test classes across up to four JVMs.
Use `test.reuseForks = false` for a fresh JVM per test class.

To run `signJar`, set `signJar.keystore` to the module-relative keystore
path and set `signJar.alias`. Supply the store password through
`YABUILD_KEYSTORE_PASSWORD`, or set `signJar.storePasswordEnv` to use
another environment variable. Set `signJar.keyPasswordEnv` when the key
has a separate password.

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
Use `classpath` for library paths, `classpathFile` for a platform-separated
classpath file, or `moduleJars` for one or more JARs produced by each named task.
Declare the tasks in `moduleJars` with `depends` as well.

Kotlin compilation takes compiler JARs from `kotlinCompilerClasspath`,
`kotlinCompilerClasspathFile`, or tasks listed in `kotlinCompilerJars`. Add the
compiler tasks to `depends` as well. Set `release` to the target Java release
as a string. It defaults to `"17"`. Use `javaHome`, `javaOptions`, and
`kotlinOptions` to select the JDK and pass compiler arguments.

`FatJarTask` merges JARs from `moduleJars`, `archives`, or `classpathFile`.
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
