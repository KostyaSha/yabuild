# Plugins

YABuild's core API lets extensions contribute project behavior, module
behavior, and CLI commands. Put the implementation and its dependencies
on YABuild's runtime classpath. Module plugins can also be loaded from a
JAR produced by a build task.

| Extension | Core API | Registration |
| --- | --- | --- |
| [Project](project.md) | `ProjectPlugin` | `services { apply(...) }` in the project script |
| [Module](module.md) | `ModulePlugin` | `plugins.init(...)` or `plugins.apply("id")` in a module script |
| [Command](command.md) | `CmdPlugin` | Extension descriptor in the command JAR |

See [class loading](../classloading.md) for project and module isolation,
and [task inputs and outputs](../modules/readme.md#task-inputs-and-outputs)
for task implementations.
