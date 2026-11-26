# Agent Instructions

## Project Overview

YABuild is a proof-of-concept build tool with a Kotlin core targeting Java 17 and Groovy and Kotlin configuration DSLs. It models projects, modules, tasks, task dependencies, and incremental inputs/outputs. The repository is a Maven multi-module project.

## Repository Layout

- `core/`: core build engine, DSL, API, graph, command-line entry points, and utilities.
- `groovy-dsl/` and `kotlin-dsl/`: configuration providers for project and module scripts.
- `extensions/`: built-in task and plugin implementations plus integration-style test resources.
- `tests/`: shared test helpers and test fixtures used by other modules.
- `docs/`: user-facing notes and module documentation.

## Build And Test Commands

- Compile and run tests: `./mvnw test`
- Package runnable artifacts: `./mvnw package`
- Run the sample build from the README after packaging:
  `java -jar extensions/target/extensions-1.0-SNAPSHOT-jar-with-dependencies.jar build -p extensions/src/test/resources/projects/arg_to_desktop/ //:task`

Use the Maven wrapper instead of a system Maven install.

## Coding Guidelines

- Follow the existing Java style in nearby files; keep changes small and local.
- Preserve Java 17 compatibility.
- Keep public API changes deliberate, especially under `core/src/main/kotlin/com/github/kostyasha/yabuild/api`.
- The Groovy DSL and `*.gdsl` files are part of the developer experience; update tests or fixtures when DSL behavior changes.
- Prefer typed model changes over stringly typed parsing when working with tasks, fields, products, or dependency paths.
- Do not remove generated service metadata under `META-INF/yabuild` without confirming the extension discovery path still works.

## Testing Notes

- Add or update JUnit 5 tests close to the behavior being changed.
- For DSL or project-loading changes, add fixtures under the relevant `src/test/resources/projects` directory.
- For task graph behavior, check existing graph and build-order assertions before introducing new helpers.
- When behavior touches packaging or CLI execution, run `./mvnw package` if time allows.

## Generated And Local Files

- Build output belongs in `target/` and should stay untracked.
- Local cache/state belongs in `.yabuild` and should stay untracked.
- IDE metadata is ignored; avoid committing editor-specific project files.
