# Roadmap

## Known limitations

- The legacy `.gdsl` descriptors provide limited code completion.
- YAML parsing and include helpers exist in extensions. Exposing them as a DSL configuration plugin is still open.

## Open work

- Allow one YABuild project to include another project.
- Add a CLI view of a target's dependency tree.
- Expand diagnostics for task input and builder configuration errors.
- Make `Product` paths relative to their module so saved build state can move with the project.
- Decide whether generated JAR metadata should retain dependency information.
- Add plugin hooks for build lifecycle events such as build failure.
- Profile memory use on a large project before adding lazy loading and unloading of task fields.
- Improve builder names and Javadoc, and standardize terminology for inputs and outputs.
- Revisit the project names used in filenames and packages.
