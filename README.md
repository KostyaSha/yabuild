# YABuild

YABuild is a proof-of-concept build tool for composing incremental task pipelines for different languages and tools. Its Kotlin engine runs on Java 17 or later.

## Features

- **Groovy and Kotlin DSLs** for projects and modules. Tasks can depend on one another across modules using paths such as `//app:package`.
- **Typed task inputs and outputs** for values and file products with metadata. Tasks can invoke other tasks through `callTask`. [Module and task reference](docs/modules/readme.md#task-inputs-and-outputs)
- **Incremental and parallel builds** with [task implementation fingerprints](docs/task-versioning.md), [parallel scheduling](docs/parallel-builds.md), and [execution explanations and selective reruns](docs/build-explain.md).
- **Extensible projects and modules** with custom plugins, configurable [class loader isolation](docs/classloading.md), and [task registration from project-built JARs](docs/classloading.md#registering-a-task-from-a-project-built-jar) in both DSLs.
- **Maven dependencies** with a [project-level TOML catalog](docs/maven-dependencies.md), direct and transitive resolution, lock files, and a shared release cache.
- **Built-in tasks** for [Java and Kotlin compilation, JAR packaging, and JUnit tests](docs/readme.md#java-module-plugin), plus ZIP archives and file synchronization.
- **CLI and build diagnostics** with `build`, `list`, [per-task output and progress](docs/build-output.md), and errors that point to task declarations.
- **IDE integration** with task browsing, running, debugging, and navigation to declarations in [IntelliJ IDEA](docs/intellij.md) and [VS Code](vscode-plugin/README.md). The IDEA plugin also provides [DSL completion and source layout import](docs/intellij.md#edit-yabuild-scripts).
- **Self-build** with `//:dist` and locked runtime and test dependencies. `//:update-dependency-locks` refreshes both locks from the catalog. [Self-build guide](docs/getting-started.md#build-yabuild-with-yabuild)

## Quick start

From the repository root with JDK 17 or later, package the CLI and run the sample.

```sh
./mvnw -DskipTests package
java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build -p extensions/src/test/resources/projects/arg_to_desktop/ //:task
```

## Documentation

- [Getting started](docs/getting-started.md)
- [Project structure and DSL examples](docs/readme.md)
- [Known limitations and roadmap](docs/roadmap.md)
