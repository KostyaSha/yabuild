
## About

This is PoC multi-lang multi-tool build tool, in a simple words a skeleton-puzzler allows to create tree (or like it modern to say nowadays "pipeline") of tasks.
There are a few fundamental things:
- tasks can return to each other any types of objects.
- tasks can be incremental. Such tasks can find what inputs are changed, maintain it's content and return result.
- tasks are absolutely not java specific, if you want to work with java - use maven or gradle.
- `Product` is a special Input/Output type which consists from File + metadata.
- simple build process: do only what you need to achieve goal of task.

## Features

- Project/module definition DSL is based on groovy because it so dynamic as ruby.
- Define module tasks in `yabuild_module.groovy` and include modules in `yabuild_project.groovy`.
- Core is written and run in Java, no more ruby GIL locks for heavy tasks in comparison to rake.
- Project contains modules which belong to project (clear terminology in comparison to gradle).
- All modules are loaded in the same JVM and exist as objects (in comparison to rake which is limited to single module).
- Tasks dependency tree read and verified after project/modules load. That allows to build task tree before running build.
- Task path uses `bazel` style path i.e. `//module/module:taskName` and there is no namespaces.
- Cross modules (project?) transparency:
  - Task in one module may depend on task in other.
  - Ability to modify any registered task from any place (forbid in future).
- Ability to call task-in-task. Inner tasks are still may be incremental.
- More `@Input`/`@Output` types (named as field or property TODO to choose one terminology) (gradle allows only files), they need to be:
  - Known class types and task's `@Input` can be converted automatically with `FieldTransform` from other class type.
  - `FieldChange` initialises and checks whether this field changed/uptodate/new.
  - `@Output` should be `Serializable`, either on next run field it treated as `NEW`.
  - `Product` is and object which check whether it's metadata or file checksum changed. There are a lot of cases when file is not changed, but dependent incremental tasks need rebuild some info.
- Enhance readability of build with clear method names and object builders. That also should to have javadocs.
- Build process debugging as a regular java project (in comparison tro gradle with hundreds of calls in a stacktrace).
- ATM various things (fields initialisation, task old state load) implemented as API in sequential way and could be paralleled in a future.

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

### Explain a build

Pass `--explain` to `build` to see the reason for each task's execution or reuse.

```shell
java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build --explain -p extensions/src/test/resources/projects/input_files/ //:task1
```

After changing `src/files/test.txt`, the explanation includes `Input 'inputFiles': contents changed for 'test.txt'.` File paths are relative to their destination in the input collection. A destination rename appears as a removal and an addition.
