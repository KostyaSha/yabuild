# Module plugins

Extend `com.github.kostyasha.yabuild.plugins.module.ModulePlugin` and
provide a public constructor taking `String` and `Module`. The constructor
receives the plugin name and owning module. Register tasks through
`module.tasksPlugin.DSL` and override `DSL` to expose a configuration object
to the module script.

If the implementation is on YABuild's classpath, initialize it by class in
`yabuild_module.kts`.

```kotlin
val tools = plugins.init(ToolsPlugin::class.java, "tools")
```

The equivalent Groovy call is
`def tools = plugins.init(pluginClass: ToolsPlugin, bindAs: "tools")`.
Both calls return the configuration object exposed by the plugin.

To support `plugins.apply("tools")`, put the fully qualified implementation
class name on a single line in `META-INF/yabuild/module-plugins/tools` in the
plugin JAR. `plugins.named(name, type)` retrieves the typed configuration of
a plugin already bound to the module. See [class loading](../classloading.md)
for isolation and loading a module plugin from a task-produced JAR.


## Java module plugin

Use `plugins.apply("java")` to apply the Java plugin with its defaults. In Kotlin,
use `applyJava` to apply and configure it with typed inputs:

~~~kotlin
import com.github.kostyasha.yabuild.tasks.jvm.applyJava

plugins.applyJava {
    javac.release = "17"
    jar.jarName = "library.jar"
}
~~~

~~~groovy
def javaPlugin = plugins.apply('java')
javaPlugin.javac.release = '17'
javaPlugin.jar.jarName = 'library.jar'
~~~

| Task | Depends on | Output |
| --- | --- | --- |
| `javac` | Configured compilation dependencies | Compiled Java and Kotlin classes |
| `resources` | | Staged resources |
| `jar` | `javac`, `resources` | JAR containing the classes and resources |
| `testJavac` | `javac` | Compiled Java and Kotlin test classes |
| `testResources` | | Staged test resources |
| `test` | `testJavac`, `testResources`, `resources` | JUnit Platform test results |
| `build` | `jar`, `test` | JAR and test results |
| `docs` | `javac` | Javadoc for Java sources |
| `signJar` | `jar` | A separate signed JAR |

The plugin uses the module's `main` source scope or the conventional
`src/main/java`, `src/main/kotlin`, and `src/main/resources` directories.
For Kotlin compilation, set `javac.kotlinCompilerClasspath` or
`javac.kotlinCompilerClasspathFile` and include the Kotlin libraries on the
compile classpath. Configure dependencies on other modules with
`javac.depends(...)` and `javac.moduleJars`.

Run `//module:jar` to package production classes and resources, `//module:test`
to run the tests against the production classes, or `//module:build` to do both.
The test branch uses the module's `test` scope or the conventional
`src/test/java`, `src/test/kotlin`, and `src/test/resources` directories.
Set `testJavac.classpath`, `testJavac.classpathFile`, or `testJavac.moduleJars`
to add the JUnit Platform Launcher, the test engine, and any other
test dependencies. Add task-produced libraries to `testJavac.depends(...)`.
Production libraries are also available to tests. Modules with no compiled
test classes skip the JUnit launch. Set `test.forks = "4"` inside
`plugins.applyJava { ... }` to distribute test classes across up to four JVMs.
Use `test.reuseForks = false` for a fresh JVM per test class.

To run `signJar`, set `signJar.keystore` to the module-relative keystore
path and set `signJar.alias`. Supply the store password through
`YABUILD_KEYSTORE_PASSWORD`, or set `signJar.storePasswordEnv` to use
another environment variable. Set `signJar.keyPasswordEnv` when the key
has a separate password.
