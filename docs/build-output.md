# Build output

A parallel build shows active tasks on separate status rows in an interactive terminal. When the list exceeds the display height, the last row shows how many additional tasks are active. Tasks can call `progress("Downloaded 3 of 8 layers")` to replace their status. `logln(...)` and completed lines written to the task’s `getPrintStream()` appear above the active rows with the task path.

CI and redirected output automatically use ordinary lines. Select a mode explicitly with `--console=plain` or `--console=rich`. Add `--log-file build.log` in either mode to append the build events, task output and explanations to a plain UTF-8 file.

For embedded builds, pass a Kotlin `BuildLogger` to `Project(projectDir, logger)` to receive typed events from either scheduler. Its `emit` method can be called by multiple workers concurrently.
