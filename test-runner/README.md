# JVM test runner

Build the library with `./yabuildw build //test-runner:jar` from the project root. The library targets Java 17.

`ForkedTestRunner.run` starts a process with a framework adapter. It delivers
its combined stdout and stderr as UTF-8 lines and reads structured
`TestEvent` records from a separate file. Both callbacks run on the calling
thread. An adapter writes events using `TestEventFile.append` and serializes
its writes if its framework invokes callbacks concurrently.

`JUnitRunner.run` starts the bundled JUnit Platform adapter in a separate JVM.
Pass the Java executable, work directory, test classes directory, and test
classpath. The classpath supplies `junit-platform-launcher` and the engine
appropriate for the suite. The adapter returns 0 on success, 1 on failure, or
2 when it discovers no tests. It supplies per-test events and writes a text
summary to the output callback. An optional positive parallelism configures
JUnit Jupiter's fixed-size pool within the JVM.

The overload with `forks` and `reuseForks` discovers the suite once and
assigns top-level test classes to up to `forks` concurrent JVMs. Nested tests
stay in their enclosing class's group. Engines that do not expose class
containers are kept together. With `reuseForks = false`, each group is
reduced to one class or one indivisible engine. Output lines and event IDs
identify their fork. The caller receives serialized callbacks and one overall
summary.
