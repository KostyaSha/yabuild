# Roadmap

## Known limitations

- The legacy `.gdsl` descriptors provide limited code completion. The
  IntelliJ IDEA plugin provides task navigation and DSL completion.

## Design decisions

- `jvmJar` records runtime dependency paths in its manifest when the build
  provides `manifestClasspath`. The build describes the deployed JAR layout.
- Use *input* and *output* for task data in the DSL and documentation. Keep
  the existing builder method names, configuration filenames, and Java package
  names for compatibility with build scripts and plugins.

## Task memory profile

A synthetic build defined 10,000 YAML `TextTask` registrations in 40 modules
with two inputs per task. Three runs used Zulu JDK 21, a 256 MiB heap, and
Serial GC. The JVM warmed up by loading and planning one module. Retained
heap was sampled after full GC while keeping the project and plans reachable.

| Phase | Retained heap | Task instances created |
| --- | ---: | ---: |
| Project created | 10.3 MiB | 0 |
| Project configured | 20.4 MiB | 0 |
| One task planned | 20.4 MiB | 1 |
| All tasks planned | 24.3 MiB | 10,000 |

Task instances are created for the selected plan, and task inputs are bound
when their prerequisites are ready. Keep that strategy. Unloading fields
would need a workload with larger input values to measure a benefit against
the cost of restoring them.
