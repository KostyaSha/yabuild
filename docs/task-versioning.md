# Task implementation changes

Choose how YABuild detects implementation changes with the task annotation:

- `@Task` or `@Task(version = Task.AUTO_VERSION)` uses automatic class checksums.
- `@Task(version = 3)` uses a manual version. Increment the number after changing the task or its helpers. This mode skips the implementation scan.

Both modes check declared inputs and recorded outputs. Switching modes triggers one execution and appears in `build --explain`.

The default automatic strategy saves SHA-256 checksums of the task class and the classes it references, following helper references transitively. It reads individual class entries from directories and JARs. Tasks using the same strategy share a project-local cache of checksums and dependencies. For classes compiled from Groovy DSL scripts, the checksum excludes debug locations, so moving an unrelated declaration between lines does not invalidate the task.

For example, `build --explain` reports `Implementation class 'library.Shared': checksum changed.` An older state without checksums gets its initial snapshot on the next automatic build.

Tracking follows static bytecode references at class granularity. A change to any method in a referenced class can invalidate its consumers. Declare helpers selected solely through reflection or service lookup as inputs, track them with a custom strategy, or use manual versioning. The traversal skips JDK classes and stops at the Kotlin and Groovy runtimes and the build engine's project, module, and task APIs. Existing always-run tasks and closures keep their execution policy.

To choose another checksum algorithm for one task, extend `ImplementationClasses` and select it in the annotation. This Groovy example keeps the built-in dependency traversal and cache.

```groovy
import com.github.kostyasha.yabuild.build.ImplementationClasses
import com.github.kostyasha.yabuild.dsl.Task
import org.apache.commons.codec.digest.DigestUtils

class Sha512Classes extends ImplementationClasses {
    @Override protected String checksum(byte[] bytes) { DigestUtils.sha512Hex(bytes) }
}

@Task(strategy = Sha512Classes)
class PackageTask extends com.github.kostyasha.yabuild.api.AbstractTask {
    void doBuild() { /* package the outputs */ }
}
```

For a different way of finding dependencies, implement `com.github.kostyasha.yabuild.api.TaskVersionStrategy` directly. Its `snapshot(task)` returns a map from stable input names to fingerprints. Give the strategy a public no-argument constructor. Selecting a different strategy class triggers one rebuild, and `--explain` names both strategies.
