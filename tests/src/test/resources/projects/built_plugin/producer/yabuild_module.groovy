package fixture.producer

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream

class ExamplePlugin extends ModulePlugin {
    ExamplePlugin(String name, Module module) { super(name, module) }
    @Override Object getDSL() { this }
}

@Task
class PluginJar extends AbstractTask {
    @Output Product jar

    void doBuild() {
        def destination = file("plugin.jar")
        byte[] bytes = module.project.scriptBytecode.classBytes(ExamplePlugin.classLoader, ExamplePlugin.name)
        new JarOutputStream(destination.newOutputStream()).withCloseable { output ->
            output.putNextEntry(new JarEntry(ExamplePlugin.name.replace('.', '/') + '.class'))
            output.write(bytes)
        }
        jar = Product.newProduct(destination)
    }
}

tasks.register("jar", PluginJar)
