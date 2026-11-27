# Explain a build

Pass `--explain` to `build` to see the reason for each task's execution or reuse.

```shell
./yabuildw build --explain -p extensions/src/test/resources/projects/input_files/ //:task1
```

After changing `src/files/test.txt`, the explanation includes `Input 'inputFiles': contents changed for 'test.txt'.` File paths are relative to their destination in the input collection. A destination rename appears as a removal and an addition.

## Always run selected tasks

Pass full task paths to `--always-run` to force them to run. Separate paths
with commas or repeat the option. With positional targets, the flag applies to
tasks in their build plan. When you omit positional targets, the listed tasks
become the targets. Other dependencies use normal cache checks.

```shell
./yabuildw build --always-run //app:compile,//lib:test
./yabuildw build --always-run //lib:compile //app:package
```

In IDEA and VS Code, choose **Always Run** from a task's context menu to
remember the setting for that YABuild root. The Tasks tree shows an exclamation
mark next to the task's hammer icon. **Force Rerun** selects tasks as build
targets for one invocation. Both actions use `--always-run`.
