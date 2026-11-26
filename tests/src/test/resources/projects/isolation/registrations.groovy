import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin
import static com.github.kostyasha.yabuild.api.isolation.IsolationMode.*

class LocalPlugin extends ModulePlugin {
    LocalPlugin(String name, Module module) {
        super(name, module)
        assert Thread.currentThread().contextClassLoader == getClass().classLoader
    }

    Object getDSL() {
        assert Thread.currentThread().contextClassLoader == getClass().classLoader
        return getClass()
    }
}

class Counter {
    static int value
}

@Task(version = 1)
class Count extends AbstractTask {
    @Output String count
    void doBuild() {
        assert Thread.currentThread().contextClassLoader == getClass().classLoader
        count = Integer.toString(++Counter.value)
    }
}

plugins.init(pluginClass: LocalPlugin, bindAs: "first")
plugins.init(pluginClass: LocalPlugin, bindAs: "second")
plugins.init(pluginClass: LocalPlugin, bindAs: "override", isolation: CLASSLOADER)

tasks.register("first", Count)
tasks.register("second", Count)
tasks.register("shared", Count) { isolation = NONE }
