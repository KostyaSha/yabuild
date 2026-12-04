import com.github.kostyasha.yabuild.plugins.yaml_config.ConfigurationUtils.readProfile
import com.github.kostyasha.yabuild.tasks.TextTask

val parameters = readProfile(file("parameters.yml"), "smoke")
tasks {
    register("ready", TextTask::class) {
        "text" setTo parameters.getValue("text")
        "fileName" setTo parameters.getValue("fileName")
    }
}
