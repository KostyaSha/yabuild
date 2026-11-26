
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
- ATM various things (fields initialization, task old state load) implemented as API in a sequential way and could be paralleled in the future.

## Known limitations
- code completion with `.gdsl`, but it has limitations.
- no IDE support atm

## Partially implemented:
- Ability extend DSL space with custom plugins i.e. `Configuration` access to yaml files (like `ext` in gradle). Right now `tasks` is an object in a module.

## WIP
- Classloading isolation for plugins
- Contribute project created Tasks in runtime and classloading isolation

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
- remember line numbers in dsl and report in error for corresponding task failure.
- IDE build protocol

## If you still want to try

```shell
./mvnw package
 java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build -p extensions/src/test/resources/projects/arg_to_desktop/ //:task

# output of 3 chained tasks that pass input/output to each other
Running task: //:task
SLF4J(I): Attempting to load provider "ch.qos.logback.classic.spi.LogbackServiceProvider" specified via "slf4j.provider" system property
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

### Parallel builds

`build --jobs 4 //:package` runs up to four independent tasks concurrently. The default is one worker and uses the sequential executor. A consumer starts once all its prerequisites have succeeded or been found up to date. A failed prerequisite blocks its consumers.

While tasks run, a separate thread binds ready inputs of waiting tasks. A task reference becomes ready after its producer completes. A provider implementing `TaskInstancesDependency` can list its producers or return an empty list for an independent input. Opaque providers and filesystem builders wait for the task’s dependencies. Both schedulers use the same incremental state and support `--explain`.

### Build output

`build --jobs 4 //:package` shows active tasks on separate status rows in an interactive terminal. When the list exceeds the display height, the last row shows how many additional tasks are active. Tasks can call `progress("Downloaded 3 of 8 layers")` to replace their status. `logln(...)` and completed lines written to the task’s `getPrintStream()` appear above the active rows with the task path.

CI and redirected output automatically use ordinary lines. Select a mode explicitly with `--console=plain` or `--console=rich`. Add `--log-file build.log` in either mode to append the build events, task output and explanations to a plain UTF-8 file.

For embedded builds, pass a Kotlin `BuildLogger` to `Project(projectDir, logger)` to receive typed events from either scheduler. Its `emit` method can be called by multiple workers concurrently.

### Explain a build

Pass `--explain` to `build` to see the reason for each task's execution or reuse.

```shell
java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build --explain -p extensions/src/test/resources/projects/input_files/ //:task1
```

After changing `src/files/test.txt`, the explanation includes `Input 'inputFiles': contents changed for 'test.txt'.` File paths are relative to their destination in the input collection. A destination rename appears as a removal and an addition.

### Task implementation changes

Choose how YABuild detects implementation changes with the task annotation:

- `@Task` or `@Task(version = Task.AUTO_VERSION)` uses automatic class checksums.
- `@Task(version = 3)` uses a manual version. Increment the number after changing the task or its helpers. This mode skips the implementation scan.

Both modes check declared inputs and recorded outputs. Switching modes triggers one execution and appears in `build --explain`.

The default automatic strategy saves SHA-256 checksums of the task class and the classes it references, following helper references transitively. It reads individual class entries from directories and JARs. Tasks using the same strategy share a project-local cache of checksums and dependencies. For classes compiled from Groovy DSL scripts, the checksum excludes debug locations, so moving an unrelated declaration between lines does not invalidate the task.

For example, `build --explain` reports `Implementation class 'library.Shared': checksum changed.` An older state without checksums gets its initial snapshot on the next automatic build.

Tracking follows static bytecode references at class granularity. A change to any method in a referenced class can invalidate its consumers. Declare helpers selected solely through reflection or service lookup as inputs, track them with a custom strategy, or use manual versioning. The traversal skips JDK classes and stops at the Groovy runtime and the build engine's project, module, and task APIs. Existing always-run tasks and closures keep their execution policy.

To choose another checksum algorithm for one task, extend `ImplementationClasses` and select it in the annotation. This Groovy example keeps the built-in dependency traversal and cache.

```groovy
import com.github.kostyasha.yabuild.build.ImplementationClasses
import com.github.kostyasha.yabuild.dsl.Task
import org.apache.commons.codec.digest.DigestUtils

class Sha512Classes extends ImplementationClasses {
    @Override protected String checksum(byte[] bytes) { DigestUtils.sha512Hex(bytes) }
}

@Task(strategy = Sha512Classes)
class PackageTask extends com.github.kostyasha.yabuild.api.AbstractTask {
    void doBuild() { /* package the outputs */ }
}
```

For a different way of finding dependencies, implement `com.github.kostyasha.yabuild.api.TaskVersionStrategy` directly. Its `snapshot(task)` returns a map from stable input names to fingerprints. Give the strategy a public no-argument constructor. Selecting a different strategy class triggers one rebuild, and `--explain` names both strategies.
