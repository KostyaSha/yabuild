# YABuild

YABuild is a proof-of-concept build tool for composing incremental task pipelines for different languages and tools. Its Kotlin engine runs on Java 17 or later.

## Features

- The build engine is written in Kotlin and runs on Java 17.
- The CLI includes two configuration modules. `groovy-dsl` reads `yabuild_project.groovy` and `yabuild_module.groovy`. `kotlin-dsl` reads the corresponding `.kts` files. Embedded applications can depend on `core` and add the configuration module they use.
- Project contains modules which belong to project (clear terminology in comparison to gradle).
- All modules are loaded in the same JVM and exist as objects (in comparison to rake which is limited to single module).
- Tasks dependency tree read and verified after project/modules load. That allows to build task tree before running build.
- Task path uses `bazel` style path i.e. `//module/module:taskName` and there is no namespaces.
- Cross-modules (project?) transparency:
  - Task in one module may depend on a task in the other.
  - Ability to modify any registered task from any place (forbid in future).
- Ability to call task-in-task. Inner tasks are still maybe incremental.
- More `@Input`/`@Output` types (named as field or property TODO to choose one terminology) (gradle allows only files), they need to be:
  - Known class types and task's `@Input` can be converted automatically with `FieldTransform` from another class type.
  - `FieldChange` initialises and checks whether this field changed/uptodate/new.
  - `@Output` should be `Serializable`, either on next run field it treated as `NEW`.
  - `Product` is and object which check whether it's metadata or file checksum changed. There are a lot of cases when the file is not changed, but dependent incremental tasks need rebuild some info.
- Enhance the readability of the build with clear method names and object builders. That also should to have javadocs.
- Build process debugging as a regular java project (in comparison to gradle with hundreds of calls in a stacktrace).
- Independent tasks can run in parallel.
  See [parallel builds](docs/parallel-builds.md) for worker settings.
- Tasks and plugins support configurable [class loader isolation](docs/classloading.md) in both DSLs.
  Custom plugins can expose services at project and module scope.
- Projects can download [Maven dependencies from a shared TOML catalog](docs/maven-dependencies.md).
  Maven resolution supports direct, transitive, and locked dependency lists with a shared release cache.
- Both DSLs can [register a task from a JAR built by another task](docs/classloading.md#registering-a-task-from-a-project-built-jar).
- The [IntelliJ IDEA plugin](docs/intellij.md) loads project tasks and shows per-task build output.
  It also supports running and debugging tasks, navigating to declarations, DSL completion, and source layout import.
- The [VS Code extension](vscode-plugin/README.md) browses, runs and debugs tasks and streams per-task output.
  Editor links jump to task declarations, including in scripts loaded with `include`.
- Incremental builds track [task implementation changes](docs/task-versioning.md). Use [`--explain` and `--rerun`](docs/build-explain.md) to inspect decisions and selectively reset saved task state.
- The CLI provides `build`, `list`, and [`graph`](docs/getting-started.md#inspect-a-task-graph), with [per-task output and progress](docs/build-output.md) and diagnostics that show the task's declaration.
- Built-in tasks cover [Java and Kotlin compilation, JAR packaging, and JUnit tests](docs/readme.md#java-module-plugin), ZIP archives, and file synchronization.
- The [self-build](docs/getting-started.md#build-yabuild-with-yabuild) packages YABuild with `//:dist` using locked runtime and test dependencies. `//:update-dependency-locks` refreshes both locks from the catalog.

## Quick start

From the repository root with JDK 17 or later, package the CLI and run the sample.

```sh
./mvnw -DskipTests package
java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build -p extensions/src/test/resources/projects/arg_to_desktop/ //:task
```

## Documentation

- [Getting started](docs/getting-started.md)
- [Project structure and DSL examples](docs/readme.md)
- [Module and task reference](docs/modules/readme.md#task-inputs-and-outputs)
- [Known limitations and roadmap](docs/roadmap.md)
