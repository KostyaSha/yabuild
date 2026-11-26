# Build output

A parallel build shows active tasks on separate status rows in an interactive terminal. When the list exceeds the display height, the last row shows how many additional tasks are active. Tasks can call `progress("Downloaded 3 of 8 layers")` to replace their status. `logln(...)` and completed lines written to the task’s `getPrintStream()` appear above the active rows with the task path.

In an interactive terminal, progress and `UPTODATE` appear in cyan, `SUCCESS` in green, and failure diagnostics and `FAIL` in red. CI and redirected output automatically use ordinary lines. Select a mode explicitly with `--console=plain` or `--console=rich`. Add `--log-file build.log` in either mode to append the build events, task output and explanations to a plain UTF-8 file.

When a DSL task fails, the diagnostic includes its task path, the file and line of its registration, and the cause. Paths are relative to the project root, including for tasks registered in an included script.

```text
[//:package] Failed (declared at scripts/archive.groovy:12): java.lang.IllegalStateException: archive missing
```

Input errors show the field, its declared type, and the received value and
runtime type. When a builder or converter fails, the diagnostic also includes
the cause. The same message appears in JSON Lines events and plain logs.

```text
[//app:package] Failed (declared at app/yabuild_module.groovy:12): Input 'name' expected java.lang.String, received false (java.lang.Boolean)
```

Values and exception details for inputs marked `serializable = false` are
redacted. Missing required inputs are reported as `null`.

For embedded builds, pass a Kotlin `BuildLogger` to `Project(projectDir, logger)` to receive typed events from either scheduler. Its `emit` method can be called by multiple workers concurrently.
