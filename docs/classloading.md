# Task and plugin class loading

Set `isolation` in a project script to choose the default for tasks, project services, and module plugins. A module can override the project default. A task registration, service entry, or module plugin registration can override either default. Both the Groovy and Kotlin DSLs accept the same `ClassLoadingPolicy` objects.

| Core mode | Class identity and state |
| --- | --- |
| `IsolationMode.NONE` | Uses the existing implementation class. Built artifacts requested in this mode share the consuming module's class loader. |
| `IsolationMode.CLASSLOADER` | Each registration gets a private class loader for its implementation, helpers and resources on its private classpath. Registrations can use different versions of a dependency and keep separate static fields. |

Tasks and plugins registered by class default to `NONE`. Tasks and plugins supplied by a producer task default to `CLASSLOADER`. They also inherit an explicit project or module policy.

## Groovy DSL

A project can isolate its tasks and keep a reporting service shared.

```groovy
import static com.github.kostyasha.yabuild.api.isolation.IsolationMode.*

isolation = CLASSLOADER
services {
    def reporting = apply(ReportingPlugin)
    reporting.named("reporting")
    reporting.isolation = NONE
}
```

A module can opt back into sharing and isolate individual registrations.

```groovy
import static com.github.kostyasha.yabuild.api.isolation.IsolationMode.*

isolation = NONE
def tools = plugins.init(pluginClass: ToolsPlugin, bindAs: "tools", isolation: CLASSLOADER)
tasks.register("compile", CompileTask) { isolation = CLASSLOADER }
```

A module can also provide the plugin JAR and its dependencies through a task that returns a `Product` or a `ProductsProvider`.

```groovy
def tools = plugins.init(module: "build-tools", task: "pluginJar",
                        pluginId: "example.ToolsPlugin", bindAs: "tools",
                        isolation: CLASSLOADER)
```

## Kotlin DSL

```kotlin
import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module

module {
    isolation = IsolationMode.CLASSLOADER
    val tools = plugins.init(ToolsPlugin::class.java, "tools", IsolationMode.NONE)
    tasks {
        register("compile", CompileTask::class) { isolation = IsolationMode.NONE }
    }
}
```

Module plugins are constructed when `plugins.init` runs, so set the module default before that call. Tasks pick up the effective policy when the build materializes them. Changing the policy ID between builds invalidates saved task state.

## Registering a task from a project-built JAR

Use `registerFromJar(name, producer, className)` when the implementation is built from project sources. The producer returns a `Product` for a single JAR or a `ProductsProvider` containing the implementation and its runtime dependencies. The class must extend `AbstractTask`, have a public zero-argument constructor, and carry the usual `@Task` annotation.

In a Groovy module, the configuration block has access to the implementation's annotated task spec.

```groovy
import static com.github.kostyasha.yabuild.api.isolation.IsolationMode.CLASSLOADER

tasks.registerFromJar("compile", "//build-tools:jar", "example.CompileTask") {
    isolation = CLASSLOADER
    description = "Compile the application"
}
```

The equivalent Kotlin registration uses the same producer path and binary class name.

```kotlin
import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module

module {
    tasks {
        registerFromJar("compile", "//build-tools:jar", "example.CompileTask") {
            isolation = IsolationMode.CLASSLOADER
            description = "Compile the application"
        }
    }
}
```

A clean `build //app:compile` builds the producer and its prerequisites during module configuration so YABuild can read the task spec. Registrations that reference the same producer reuse its output for that project load. A producer in the consumer's own module must already be registered at the call site. Subsequent builds use the usual incremental state and task version strategy.

## Sharing types and extending the policy

An isolated loader searches its own classpath first and delegates missing dependencies to its parent. YABuild API types, DSL contracts and the Groovy and Kotlin runtimes keep their shared identity. For custom values exchanged between a task and its callers, put their types in a shared API JAR or declare them in the task annotation, for example `@Task(sharedTypes = Report.class)` in Java. Build-script callbacks and values passed to a task retain their original class loaders.

Implement `com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy` to supply another loader or customize the private classpath. Give the policy a stable ID that identifies its configuration for incremental builds. For example, a Kotlin policy can add a project-local tool JAR.

```kotlin
object ToolPolicy : ClassLoadingPolicy {
    override val id = "tools-v1"

    override fun loader(request: ClassLoadingRequest): ClassLoader {
        val tools = request.project.file("tools/compiler.jar").toURI().toURL()
        return request.isolatedLoader(listOf(tools) + request.classpath)
    }
}
```

Assign `ToolPolicy` to the same `isolation` property. When embedding YABuild, close the `Project` after its last build to release module realms and loaders created by `request.isolatedLoader()`. A policy that supplies its own loader manages that loader's lifetime.

## JavaTask entry points

`JavaTask.isolationMode` controls the compiled Java entry point inside the task. Use the constants from `com.github.kostyasha.yabuild.tasks.java.IsolationMode`.

| JavaTask mode | Where the entry point runs |
| --- | --- |
| `ISOLATION_NONE` | In the module's shared realm |
| `ISOLATION_CLASSLOADER` (default) | In a private loader on the build thread |
| `ISOLATION_FORK` | In a child JVM |

The entry point needs a public zero-argument constructor. If it implements `Runnable`, YABuild calls `run()` after construction. A failed entry point fails the task.
