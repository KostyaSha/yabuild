
## About

This is PoC multi-lang multi-tool build tool, in a simple words a skeleton-puzzler allows to create tree (or like it modern to say nowadays "pipeline") of tasks.
There are a few fundamental things:
- tasks can return to each other any types of objects.
- tasks can be incremental. Such tasks can find what inputs are changed, maintain it's content and return result.
- tasks are absolutely not java specific, if you want to work with java - use maven or gradle.
- `Product` is a special Input/Output type which consists from File + metadata.
- simple build process: do only what you need to achieve goal of task.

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
- Tasks and plugins support configurable [class loader isolation](docs/classloading.md) in both DSLs.
- Projects can download [Maven dependencies from a shared TOML catalog](docs/maven-dependencies.md).
- Both DSLs can [register a task from a JAR built by another task](docs/classloading.md#registering-a-task-from-a-project-built-jar).
- The [IntelliJ IDEA plugin](docs/intellij.md) loads project tasks and shows per-task build output.
- The [VS Code extension](vscode-plugin/README.md) browses, runs and debugs tasks and streams per-task output.

## Known limitations
- code completion with `.gdsl`, but it has limitations.

## Partially implemented:
- Ability extend DSL space with custom plugins i.e. `Configuration` access to yaml files (like `ext` in gradle). Right now `tasks` is an object in a module.

## TODO
- During groovy AST transformation store line number for future error reporting and ide integration (jump to task defition).
- Ability to include project in project.
- CLI commands to print tasks/tree, build etc.
- Enhanced error reporting. (i.e. fluent builder, which module, which task, which field, what is wrong)
- Convert GDSL code completion into IDEA plugin with PSI (see limitations)
- Make `Product` contextual to module, so project cache can be relocatable.
- Define whether we need in jar meta all dependencies info (legacy stuff).
- Plugins with hooks into lifecycle: i.e. build failure notifications
- Lazy loading/unloading fields data for executed tasks (measure/profile RAM on a big project first)
- Find better project name for files and packages.

## If you still want to try

```shell
./mvnw package
 java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build -p extensions/src/test/resources/projects/arg_to_desktop/ //:task

# output of 3 chained tasks that pass input/output to each other
Running task: //:task
Execution order:
 -> //:out
 -> //:input-output
 -> //:task
> Executing //:out out ALWAYSRUN
  Returning output string 'out string'
> Executing //:input-output input-output NEW
  Assigning output string from input string: 'out string'
> Executing //:task task ALWAYSRUN
  Printing input: 'StringProvider{value='out string'}'
  Task output is empty, returning null.
Total execution time: 16 ms
```

## Build YABuild with YABuild locally

Use JDK 17 or newer. From the repository root, create the initial launcher with
Maven, then build the distribution with YABuild.

```sh
./mvnw -DskipTests package
java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build //:dist
```

YABuild reads the direct dependencies in `libs.versions.toml` and downloads
the versions pinned in `runtime-deps.lock` and `test-deps.lock`. Later builds
reuse the shared Maven cache.
The distribution build compiles the Java and Kotlin modules, runs both
JUnit test suites, and puts the runnable
`yabuild.jar`, module JARs, and `yabuild-docs.zip` in `target/yabuild/dist/`.
You can also build `//core:jar`, `//:test`, or `//:docs` with the same launcher.

Keep the catalog and POM versions in sync when changing build dependencies.
Run the update task to resolve the new Maven graph and refresh both lock files.

```sh
java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build //:update-dependency-locks
```
