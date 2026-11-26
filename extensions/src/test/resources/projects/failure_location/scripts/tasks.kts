import com.github.kostyasha.yabuild.TaskFailureLocationTest.BrokenTask
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl.module

module {
    tasks {
        register("brokenKotlin", BrokenTask::class)
    }
}
