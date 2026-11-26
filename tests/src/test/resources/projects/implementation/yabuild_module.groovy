package projects.implementation

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.dsl.Task
import library.Bridge
import library.Shared
import library.Unrelated

class LocalHelper {
    static String value() { Bridge.value() }
}

@Task(version = Task.AUTO_VERSION)
class First extends AbstractTask {
    void doBuild() { file("value").text = LocalHelper.value() }
}

@Task
class Second extends AbstractTask {
    void doBuild() { file("value").text = Shared.value() }
}

@Task(version = 7)
class Manual extends Second {}

@Task
class Independent extends AbstractTask {
    void doBuild() { file("value").text = Unrelated.value() }
}

@Task
class All extends AbstractTask {
    void doBuild() {}
}

tasks.register("first", First)
tasks.register("second", Second)
tasks.register("independent", Independent)
tasks.register("manual", Manual)
tasks.register("all", All) { depends("first", "second", "independent", "manual") }
