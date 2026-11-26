# Explain a build

Pass `--explain` to `build` to see the reason for each task's execution or reuse.

```shell
java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build --explain -p extensions/src/test/resources/projects/input_files/ //:task1
```

After changing `src/files/test.txt`, the explanation includes `Input 'inputFiles': contents changed for 'test.txt'.` File paths are relative to their destination in the input collection. A destination rename appears as a removal and an addition.
