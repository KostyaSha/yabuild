# YABuild for Visual Studio Code

Open a trusted workspace folder and select **YABuild** in the secondary sidebar. Click **Sync Tasks** to load the workspace's first folder, or **Choose Project Folder** to load another build within the workspace. The project is the root of the task tree and each module has its own branch.

Use **Enable Auto Sync** next to **Sync Tasks** to refresh the task tree and editor links whenever a Groovy, Kotlin, or YAML configuration file in the selected project is saved, created, renamed or deleted. The check mark indicates that auto-sync is on. Changes made during a build or debug session are refreshed when it finishes. VS Code remembers this choice for the workspace. Auto-sync starts off and can be toggled again from the same button.

In the task tree or the **Build** window, right-click a task row and choose **Go to Declaration** to open its registration line, including in scripts loaded with `include`. This action appears for tasks with a known source location. In **Build**, choose **Run Task** or **Debug Task** on any task row to start a new build from the same project folder. Select task rows with **Ctrl-click** (**Cmd-click** on macOS) or **Shift-click** for a range, then right-click a selected row and choose **Force Rerun Task**. This starts one build and forces the selected tasks to run. Up-to-date dependencies reuse their cached results.

Hover over a task or right-click it to **Run Task** or **Debug Task**. The **Build** view shows one row per executing task, including dependencies. Click a row to follow that task's output, or click the build root for combined output. **Stop** cancels the current operation. By default YABuild uses the number of processors available to its JVM. Set `yabuild.jobs` to override the worker limit.

Expand a JUnit task in **Build** to browse the suites and tests. Select a test to
see its captured output and stack trace. Use **Rerun Test** on an individual
test to run it with the current sources. Its build dependencies can reuse
saved outputs.

Right-click a task in **Tasks** or **Build** and choose **Inspect Saved State**
to open its recorded inputs and output as JSON.

After **Sync Tasks**, the editor shows **Run** and **Debug** above each known task declaration in Groovy, Kotlin, and YAML configuration. When several tasks share a line, each action includes the full task path. With auto-sync off, click **Sync Tasks** after editing a file to refresh its CodeLens links.

The extension bundles the CLI. It uses Java from `JAVA_HOME` or the extension host's PATH. Use JDK 17 or 21. Debugging requires **Debugger for Java** (`vscjava.vscode-java-debug`). It attaches to the build JVM before project scripts execute. Processes launched by individual tasks have their own JVM or runtime.

## Build and install

From the repository root, run:

```sh
./yabuildw build //:cli
cd vscode-plugin
npm test
npm run package
```

Select **Extensions: Install from VSIX…** and choose the `vscode-plugin/target/yabuild-<version>.vsix` matching the YABuild version in `VERSION`. Packaging uses Node.js 22.12 or newer and npm.
