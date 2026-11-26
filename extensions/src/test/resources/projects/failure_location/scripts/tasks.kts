import com.github.kostyasha.yabuild.TaskFailureLocationTest.BrokenTask

tasks {
    register("brokenKotlin", BrokenTask::class)
}
