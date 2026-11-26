# IntelliJ IDEA plugin

Install the plugin ZIP via **Settings → Plugins → ⚙ → Install Plugin from Disk**. The ZIP includes the YABuild CLI, which runs in a separate JVM. The plugin targets IntelliJ IDEA 2026.2 (build 262). It runs the CLI with `JAVA_HOME/bin/java` when set, or `java` on the IDE’s shell path. Use JDK 17 or 21 for Kotlin configuration scripts.

Open **View → Tool Windows → YABuild**. Click **Load tasks** to evaluate the open project's configuration and list its tasks by full path. **Choose folder…** loads a different YABuild root, including an example project inside a larger repository. IDEA remembers that directory for the project. Both actions evaluate the configuration scripts of the selected project.

Select a task and click **Run**, or double-click it. **Jobs** controls the maximum number of parallel tasks and defaults to one. In the **Build** window, select a task row to read its output. The build root contains project diagnostics and direct process output. Use the IDE's background task indicator to cancel a running command.

When a task fails, double-click its error in the **Build** tree to open the DSL file at the registration line. For a task registered through `include`, this opens the included script.

After loading the task list, click ▶ in the editor gutter next to a Groovy or Kotlin task declaration to run it with the current **Jobs** setting. Included scripts also show these buttons. If one line registers several tasks, choose a task by its full path. Reload the task list after editing a script to refresh its buttons.

## Build the ZIP

Run the Maven wrapper from the repository root. Set `idea.home` to the IDEA installation containing `lib/`, and `idea.javac` to a compiler that can read its platform classes. For example, on macOS:

```sh
idea_sdk="$HOME/Applications/IntelliJ IDEA.app/Contents"
./mvnw "-Didea.home=$idea_sdk" "-Didea.javac=$idea_sdk/jbr/Contents/Home/bin/javac" package
```

The archive is `idea-plugin/target/yabuild-idea-1.0-SNAPSHOT-plugin.zip`. Ordinary Maven builds of the engine do not require an installed IDE.

## CLI event protocol, version 1

Both `list -p ROOT` and `build -p ROOT [-j N] //module:task` accept `--events-file PATH`. Each invocation creates or truncates its own UTF-8 JSON Lines file and flushes every complete record. Protocol output replaces the engine's console renderer. Direct stdout and stderr remain available for unscoped process diagnostics. Use separate paths for the event stream and the optional plain `--log-file`.

| Record type | Fields | Meaning |
| --- | --- | --- |
| `protocol` | `version` | First record, currently `1` |
| `tasks` | `paths`, `declarations` | Sorted runnable task paths and a map from task path to known declaration (`file`, one-based `line`), emitted after successful project loading |
| `progress` | `task`, `detail` | Create or update a task row, including during early input preparation |
| `inputPrepared` | `task`, `field` | An input is ready |
| `message` | `task`, `text`, optional `declaration` | Append output to the task, or to the build root when `task` is null. A task failure with a known declaration includes its DSL `file` (relative to the selected build root where possible) and one-based `line` inside `declaration`. |
| `finished` | `task`, `result` | Close the task row with `SUCCESS`, `UPTODATE`, or `FAIL` |

The process exit code gives the overall command result, including failures before tasks start. A reader must keep a partial UTF-8 line until its newline arrives and drain the file once more after process exit. Ordering is preserved within the stream. Events from concurrent tasks can interleave.
