import com.github.kostyasha.yabuild.InputDiagnosticsTest.InputTask

tasks {
    register("badProducts", InputTask::class) {
        InputTask::label setTo "valid"
        "files" setTo arrayListOf(false)
    }
}
