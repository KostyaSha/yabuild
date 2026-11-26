import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module
import com.github.kostyasha.yabuild.tasks.EmptyTask

@com.github.kostyasha.yabuild.dsl.Task(version = 1)
class LocalTask : com.github.kostyasha.yabuild.api.AbstractTask() {
    override fun doBuild() { check(javaClass.classLoader === Thread.currentThread().contextClassLoader) }
}

module {
    isolation = IsolationMode.NONE
    description = "Kotlin DSL module"

    tasks {
        register("first", EmptyTask::class)
        register("second", LocalTask::class) {
            isolation = IsolationMode.CLASSLOADER
            depends("first")
        }
    }
}
