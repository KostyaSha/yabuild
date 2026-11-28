# Command plugins

Implement `com.github.kostyasha.yabuild.commands.CmdPlugin`, annotate the
class with picocli's `@Command`, and provide a public no-argument
constructor. YABuild registers the command under the annotation's
`name` when it starts the CLI.

```java
package example;

import com.github.kostyasha.yabuild.commands.CmdPlugin;
import picocli.CommandLine.Command;

@Command(name = "greet", mixinStandardHelpOptions = true)
public final class GreetCommand implements CmdPlugin, Runnable {
    @Override
    public void run() {
        System.out.println("Hello from YABuild");
    }
}
```

In the command JAR, add the resource
`META-INF/yabuild/com.github.kostyasha.yabuild.commands.CmdPlugin`
with one fully qualified command class name per line. This example uses
`example.GreetCommand`. With the binary distribution launcher, set
`YABUILD_CLASSPATH` to include the command JAR, then run
`yabuild greet`. The built-in distribution's `wrapper` command uses the
same registration mechanism.

Existing plugins using the deprecated `YABuildCmd` interface and descriptor
still load. To migrate, update the interface and rename the descriptor to
`com.github.kostyasha.yabuild.commands.CmdPlugin`.
