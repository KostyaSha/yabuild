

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

Declare tasks in `app/yabuild_module.kts`. This example uses the built-in `EmptyTask` from the CLI distribution.

```kotlin
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module
import com.github.kostyasha.yabuild.tasks.EmptyTask

module {
    tasks {
        register("prepare", EmptyTask::class)
        register("build", EmptyTask::class) {
            depends("prepare")
        }
    }
}
```

Run the pipeline with `build //app:build`. When both DSL modules are installed, each included module can use its own configuration language.
