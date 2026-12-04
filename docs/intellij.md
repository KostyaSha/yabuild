# IntelliJ IDEA plugin

Install the plugin ZIP via **Settings → Plugins → ⚙ → Install Plugin from Disk**. The ZIP includes the YABuild CLI, which runs in a separate JVM. The plugin targets IntelliJ IDEA 2026.2 (build 262). It runs the CLI with `JAVA_HOME/bin/java` when set, or `java` on the IDE’s shell path. Use JDK 17 or 21 for Kotlin configuration scripts.

When the selected root of a trusted project contains an executable `yabuildw` (`yabuildw.cmd` on Windows), IDEA uses it for Sync, Run, Debug, and Force Rerun. The wrapper chooses the YABuild JAR and its classpath, including task and plugin JARs. It must forward the CLI arguments, including `--events-file`, and return the CLI exit code. For Debug, the wrapper must pass the inherited `JDK_JAVA_OPTIONS` to the YABuild JVM. A project without a wrapper uses the CLI bundled with the IDEA plugin.

When working on the YABuild repository itself, the wrapper uses `target/yabuild/cli/yabuild.jar` when available. Refresh it with `./yabuildw build //:cli` or build `//idea-plugin:dist`. On a clean checkout, the terminal wrapper downloads the pinned YABuild 0.1.2 distribution. Set `YABUILD_BOOTSTRAP=1` to force the pinned release.

Open **View → Tool Windows → YABuild**. Click the **Sync** icon on the top toolbar to evaluate the open project's configuration and show its task tree. The selected project folder is the root. The root and submodules each have a **Tasks** group for their own tasks. **Choose folder…** loads a different YABuild root, including an example project inside a larger repository. IDEA remembers that directory for the project. Both actions evaluate the configuration scripts of the selected project.

Toggle **Auto Sync** next to **Sync** to load tasks immediately and refresh the task tree and editor gutter when the wrapper or Groovy, Kotlin, or YAML configuration changes under the selected root. IDEA remembers the toggle for each project. It defaults to off. Edits made during a run or debug session are grouped into a refresh after the session finishes.

In the task tree or the **Build** window, right-click a task row and choose **Go to Declaration** to open its registration line, including in scripts loaded with `include`. This action appears for tasks with a known source location. In **Build**, choose **Run** or **Debug** on any task row to start a new build from the same project folder. Select task rows with **Ctrl-click** (**Cmd-click** on macOS) or **Shift-click** for a range, then right-click a selected row and choose **Force Rerun**. This starts one build and forces the selected tasks to run. Up-to-date dependencies reuse their cached results.

Right-click a task and choose **Run** or **Debug**. The same actions are available in the toolbar. Double-click runs the task. **Debug** starts the CLI under the IDEA Java debugger, so breakpoints can stop the build JVM during configuration and task execution. Tasks that fork a separate process run outside that debug session. **Jobs** controls the maximum number of parallel tasks and defaults to one. In the **Build** window, select a task row to read its output. The build root contains project diagnostics and direct process output. Click the red **Stop** button in the **Build** toolbar to cancel the selected YABuild run.

When a task fails, double-click its error in the **Build** tree to open the DSL file at the registration line. For a task registered through `include`, this opens the included script.

Expand **Saved State** next to **Tasks** in a module and double-click a task to see its **Inputs** and **Output** tabs. If the task has no saved snapshot, IDEA displays a message. You can also select a task and click the magnifying glass in the YABuild toolbar or choose **Inspect Saved State** in the task's context menu in the task tree or **Build**. In **Inputs**, each row shows an input name and its declared type. Names in bold have saved values to inspect below. The first populated input is selected when the dialog opens.

Task-backed inputs have separate **Tasks** and product tabs. **Products** shows the products saved with the input. **Latest saved products** shows the producers' current saved outputs for inputs that store task paths. The product table shows **Virtual path**, **mtime**, **Size (bytes)**, **Hash**, **Meta**, and **Absolute path** in that order. The **Output** tab shows the task's saved result and counts the products in its lists. To export the snapshot from the terminal, use `./yabuildw task-state --output-file snapshot.json //module:task`.

When a YABuild task starts JUnit, expand that task in **Build** to see its test tree. Select a test to see its captured stdout, stderr, and failure stack trace. Threads created by the test share its log while the test is active. Output from threads without a test context, including existing thread pools, appears in the test task's log. The same run is available in the **Run** tool window. If you use a wrapper, point it to a YABuild CLI that emits test events.

Use IDEA's regular **Run** action on a JUnit test class or method, a JUnit package configuration such as **Run All Tests**, or a Java or Kotlin application entry point. In a trusted YABuild project, the run configuration uses **Build with YABuild**. For tests, the bundled CLI builds the test prerequisites and compiles the test sources in a temporary directory. For applications, it builds the owning `jvmJar` and supplies that JAR and its runtime dependencies. IDEA uses its native runner and shows the results in **Run**.

After opening a project or changing dependencies, click **YABuild → Sync**. Sync prepares classpath dependencies and imports the libraries for the main and test source sets into IDEA. This lets IDEA resolve imports and recognize JUnit tests in the editor.

After a build finishes, right-click an individual test in **Build** and choose **Rerun Test**. YABuild runs the test with the current sources and shows its output in a new build. Build dependencies use their normal cache checks. If you use a wrapper, its CLI must support `build --test-id ID //module:task`.

After loading the task list, click ▶ in the editor gutter next to a Groovy, Kotlin, or YAML task declaration to choose **Run** or **Debug** with the current **Jobs** setting. The menu also works in included configuration files. If one line registers several tasks, each task has its own pair of actions labeled with its full path. With **Auto Sync** off, click **Sync** after editing a file to refresh its buttons.

## Saved run configurations

Choose **Run → Edit Configurations → + → YABuild**, or right-click a task under
**Tasks** and choose **Create Run Configuration…** to prefill its project folder
and task path. A configuration can run several tasks, for example
`//core:jar //:test`. **CLI arguments** are passed to `yabuild build`. For example,
`--jobs 4 --explain` sets the worker limit and shows cache diagnostics. With a CLI
that supports `--input`, you can also pass `--input "//core:someTask.message=hello world"`.

Select a **JDK** for the YABuild JVM or use the project SDK. If the project has
no SDK, YABuild uses `JAVA_HOME` or the `java` on the command path. **VM options**
and **Environment variables** apply to this launch. Start a saved configuration
with IDEA's **Run** or **Debug**. The **Build** window shows structured task output.

The **Run Configurations** group sits next to **Tasks** and **Saved State** in
the YABuild tool window. Double-click a configuration to run it, or use its
context menu for **Run**, **Debug**, and **Edit Configuration…**. Saved
configurations for a single module appear under that module once it is loaded.
Configurations spanning several modules appear under the project root.

## Edit YABuild scripts

IntelliJ opens `yabuild_project.kts` and `yabuild_module.kts` as Kotlin
scripts. The Kotlin plugin formats them and resolves the appropriate YABuild
DSL receiver. The editor uses the local or installed wrapper distribution when
available. **Sync** supplies the classpath reported by the project’s CLI,
including JARs from `YABUILD_CLASSPATH`. IntelliJ opens
`yabuild_project.groovy` and `yabuild_module.groovy` with the YABuild editor.

With a locally built wrapper distribution, **Go to Declaration** opens the
matching sources in the YABuild checkout. For a shared distribution, **Sync**
caches `yabuild-<version>-sources.zip` and `yabuild-docs.zip` alongside
the wrapper installation. Older GitHub releases can use their tag archive
for sources. **YABuild Documentation** in the tool window opens the README
from the local checkout or the downloaded documentation. Use the optional
`distributionSourcesUrl` and `distributionDocsUrl` wrapper properties when
the archives are hosted at different URLs.

Use **Basic Completion** for DSL commands, task inputs, built-in task classes,
and task paths in calls such as `depends(...)`. Use **Go to Declaration** on
a task path to open its registration. **Sync** supplies the paths and
locations of tasks from other modules and included scripts.

**Quick Documentation** shows Javadoc for Java task classes and inputs when
their sources are available, including Java tasks bundled with YABuild. It
also describes the built-in DSL commands and the inputs to `jvmJar` and
`fatJar`.

**Sync** and **Auto Sync** apply `sourceScopes` to IDEA. Each YABuild module
with declared scopes gets its own IDEA module if its directory has no exact
content-root match, including directories inside the root IDEA module. YABuild
names these modules after their project-relative paths (for example, `//tools/tests`
becomes `yabuild.tools.tests`). Sync renames previously generated modules that
used the directory hash. Java and Kotlin directories in a `TEST` scope become
test source roots, including named scopes such as `integrationTest`. Sync moves
roots previously added by YABuild and matching folders from IDEA's default
source sets to the corresponding module. It reports conflicting source
kinds and folders assigned to unrelated modules. **Apply Source Layout**
reapplies the last loaded scopes.

## Build the ZIP

Run the YABuild wrapper from the repository root. Set `IDEA_HOME` to the IDEA installation containing `lib/`. The build uses the installation's bundled compiler when available. Set `IDEA_JAVA_HOME` to use another JDK that can read the platform classes.

```sh
IDEA_HOME="$HOME/Applications/IntelliJ IDEA.app/Contents" ./yabuildw build //idea-plugin:dist
```

The archive is `idea-plugin/target/plugin/yabuild-idea-plugin.zip`.

## CLI event protocol, version 1

Both `list -p ROOT` and `build -p ROOT [-j N] //module:task` accept `--events-file PATH`. Each invocation creates or truncates its own UTF-8 JSON Lines file and flushes every complete record. Protocol output replaces the engine's console renderer. Direct stdout and stderr remain available for unscoped process diagnostics. Use separate paths for the event stream and the optional plain `--log-file`.

| Record type | Fields | Meaning |
| --- | --- | --- |
| `protocol` | `version` | First record, currently `1` |
| `tasks` | `paths`, `declarations`, optional `sourceScopes`, `scriptClasspath`, `moduleDirectories`, and `moduleProjectRoots` | Sorted runnable task paths and known declarations (`file`, one-based `line`). The `list` command also reports source scopes, the CLI's classpath for Kotlin script analysis, and the directories and project roots of included modules where they differ from the main build. |
| `progress` | `task`, `detail` | Create or update a task row, including during early input preparation |
| `inputPrepared` | `task`, `field` | An input is ready |
| `test` | `task`, `kind`, optional `id`, `parentId`, `name`, `suite`, `durationMillis`, `text`, `details`, `stderr`, `selector` | JUnit run boundaries, test and suite lifecycle, and captured output. Test IDs are scoped to a task. A leaf's start event can provide a `selector` for reruns. |
| `message` | `task`, `text`, optional `declaration` | Append output to the task, or to the build root when `task` is null. A task failure with a known declaration includes its DSL `file` (relative to the selected build root where possible) and one-based `line` inside `declaration`. |
| `finished` | `task`, `result` | Close the task row with `SUCCESS`, `UPTODATE`, or `FAIL` |

The process exit code gives the overall command result, including failures before tasks start. A reader must keep a partial UTF-8 line until its newline arrives and drain the file once more after process exit. Ordering is preserved within the stream. Events from concurrent tasks can interleave.
