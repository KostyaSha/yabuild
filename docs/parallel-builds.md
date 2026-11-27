# Parallel builds

`build` defaults to one worker per processor available to the JVM. `build --jobs 4 //:package` overrides that limit and runs up to four independent tasks concurrently. Use `--jobs 1` for sequential execution. A consumer starts once all its prerequisites have succeeded or been found up to date. A failed prerequisite blocks its consumers.

While tasks run, a separate thread binds ready inputs of waiting tasks. A task reference becomes ready after its producer completes. A provider implementing `TaskInstancesDependency` can list its producers or return an empty list for an independent input. Opaque providers and filesystem builders wait for the task’s dependencies. Both schedulers use the same incremental state and support `--explain`.
