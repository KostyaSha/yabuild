## Description

Module contains services which accessed via "service name" variable. 
`tasks` is a builtin module which allows to use tasks functionality.

## Tasks
The `tasks` service registers and configures tasks. Use a path such as
`//module/submodule:taskName` to refer to a task from another module.
The engine validates dependencies when loading the project and schedules the
requested targets and their prerequisites.


### register
Registers task. During registration task class must be specified.

```groovy
tasks.register("input", PrintInputTask) {
    // body that configures task inputs
    input = "input"
}
```

### named

Allows to get reference to task that already registered or will be registered later. Under the hood it returns `TaskInstance` object that is not a real task (because task may be registered or initialized later).
In case of referencing not registered task build will fail, because it would be impossible to resolve input. 

```groovy
def inputTask = tasks.named("input")

// later could be references as input for task
tasks.register("sdf", TestTask) {
    depends(inputTask)
    // or 
    depends("input")
}
```

### modify
Only for migration purposes allows to change already registered task. Order of multiple modifications is not guaranteed. 

```groovy
// later could be references as input for task
tasks.modify("sdf") {
    depends(inputTask)
}

tasks.modify("//module:task4") {
    input = "task4 from 'module' will be modified from any place"
}
```

## Task inputs and outputs

A task can pass its `@Output` value to a downstream task's `@Input`. Use a
serializable value for outputs saved in incremental state. A `Product`
describes a file with a destination path and metadata. Incremental file
inputs can detect changes to content or metadata.

Saved task state records a module-relative path for each `Product` inside
the project, alongside the original path for older readers. After moving a
project with its `.yabuild` directories, YABuild resolves those products from
the new module directory. Products outside the project still use their
absolute paths. Snapshots written by older versions continue to load and
retain their original paths until the task saves a new snapshot.

Task extensions can supply a `FieldTransform` to convert an input value to
the type its task expects and a `FieldChange` to compare the value with
previously saved state. [Explain a build](../build-explain.md) shows how
these checks affect execution.

Task implementations can call another task through `AbstractTask.callTask`
and consume its output. The called task uses the same task executor and
can maintain its own incremental state.

