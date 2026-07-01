import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module
import com.github.kostyasha.yabuild.tasks.EmptyTask

module {
    description = "Kotlin DSL module"

    tasks {
        register("first", EmptyTask::class)
        register("second", EmptyTask::class) {
            depends("first")
        }
    }
}
