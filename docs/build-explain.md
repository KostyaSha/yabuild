# Explain a build

Pass `--explain` to `build` to see the reason for each task's execution or reuse.

```shell
java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build --explain -p extensions/src/test/resources/projects/input_files/ //:task1
```

After changing `src/files/test.txt`, the explanation includes `Input 'inputFiles': contents changed for 'test.txt'.` File paths are relative to their destination in the input collection. A destination rename appears as a removal and an addition.

## Force a rerun

Pass fully qualified task paths to `--rerun` to reset their saved state and execute them once. Separate paths with commas or repeat the option.

```shell
cli=extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar
java -jar "$cli" build --rerun //app:compile,//lib:test
java -jar "$cli" build //app:package --rerun //app:compile --rerun //lib:test
```

The build includes the listed tasks, the optional positional target, and their dependencies. Shared dependencies run through normal cache checks once. A successful rerun saves fresh state for the next build. Add `--explain` to see which tasks had their state reset.
