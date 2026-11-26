import com.github.kostyasha.yabuild.api.Project
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin
import static com.github.kostyasha.yabuild.api.isolation.IsolationMode.*

class Service extends ProjectPlugin {
    Service(Project project) {
        super(project)
        assert Thread.currentThread().contextClassLoader == getClass().classLoader
    }

    void apply(Module module) {
        assert Thread.currentThread().contextClassLoader == getClass().classLoader
    }
}

debug = false
isolation = CLASSLOADER
includeModule("child")
services {
    apply(Service).named("isolated")
    def shared = apply(Service)
    shared.named("shared")
    shared.isolation = NONE
}
