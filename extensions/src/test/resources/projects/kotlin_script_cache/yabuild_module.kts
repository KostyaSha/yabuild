import com.github.kostyasha.yabuild.tasks.EmptyTask
import fixture.ScriptClasspath

tasks {
    register(ScriptClasspath.TASK_NAME, EmptyTask::class)
    register(System.getProperty("yabuild.test.kotlin.script.mode"), EmptyTask::class)
}
