# Parallel builds

`build --jobs 4 //:package` runs up to four independent tasks concurrently. The default is one worker and uses the sequential executor. A consumer starts once all its prerequisites have succeeded or been found up to date. A failed prerequisite blocks its consumers.

While tasks run, a separate thread binds ready inputs of waiting tasks. A task reference becomes ready after its producer completes. A provider implementing `TaskInstancesDependency` can list its producers or return an empty list for an independent input. Opaque providers and filesystem builders wait for the task’s dependencies. Both schedulers use the same incremental state and support `--explain`.
