# Agent Instructions

## Project Overview

YABuild is a proof-of-concept build tool with a Kotlin core targeting Java 17 and Groovy and Kotlin configuration DSLs. It models projects, modules, tasks, task dependencies, and incremental inputs/outputs. The repository builds itself through the YABuild wrapper.

## Repository Layout

- `core/`: core build engine, DSL, API, graph, command-line entry points, and utilities.
- `groovy-dsl/` and `kotlin-dsl/`: configuration providers for project and module scripts.
- `extensions/`: built-in task and plugin implementations plus integration-style test resources.
- `tests/`: shared test helpers and test fixtures used by other modules.
- `docs/`: user-facing notes and module documentation.

## Build And Test Commands

- Compile and run tests with `./yabuildw build //:test`.
- Package runnable artifacts with `./yabuildw build //:dist`.
- Run the sample from the README with
  `./yabuildw build -p extensions/src/test/resources/projects/arg_to_desktop/ //:task`.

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
- When behavior touches packaging or CLI execution, run `./yabuildw build //:dist` if time allows.

## Generated And Local Files

- Build output belongs in `target/` and should stay untracked.
- Local cache/state belongs in `.yabuild` and should stay untracked.
- IDE metadata is ignored; avoid committing editor-specific project files.
