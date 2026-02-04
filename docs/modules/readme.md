## Description

Module contains services which accessed via "service name" variable. 
`tasks` is a builtin module which allows to use tasks functionality.

## Tasks
Tasks service provide multiple methods to work with a tasks. Task reference is uses `bazel` syntax `//module/sudmodule:taskname`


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

