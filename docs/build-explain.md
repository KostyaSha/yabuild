# Explain a build

Pass `--explain` to `build` to see the reason for each task's execution or reuse.

```shell
./yabuildw build --explain -p extensions/src/test/resources/projects/input_files/ //:task1
```

After changing `src/files/test.txt`, the explanation includes `Input 'inputFiles': contents changed for 'test.txt'.` File paths are relative to their destination in the input collection. A destination rename appears as a removal and an addition.

## Force a rerun

Pass fully qualified task paths to `--rerun` to reset their saved state and execute them once. Separate paths with commas or repeat the option.

```shell
./yabuildw build --rerun //app:compile,//lib:test
./yabuildw build //app:package --rerun //app:compile --rerun //lib:test
```

The build includes the listed tasks, the optional positional target, and their dependencies. Shared dependencies run through normal cache checks once. A successful rerun saves fresh state for the next build. Add `--explain` to see which tasks had their state reset.

## Always run selected tasks

Use `--always-run` to run named tasks whenever the requested build already
includes them. Pass full task paths, separated by commas or repeated options.

```shell
./yabuildw build --always-run //lib:compile //app:package
```

In IDEA and VS Code, choose **Always Run** from a task's context menu to
remember the setting for that YABuild root. The Tasks tree shows an exclamation
mark next to the task's hammer icon. The IDE invokes the CLI with
`--always-run` on subsequent builds.
