package fixture.tools

import com.github.kostyasha.yabuild.api.*
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.dsl.TaskSpec
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream

class Greeting {
    static String text(String name) { "hello " + name }
}

enum Style { PLAIN }

class GreetingSpec extends TaskSpec {
    GreetingSpec(TaskInstance task) { super(task) }
    void greet(String value) {
        propertyMissing("who", value)
    }
}

@Task(value = GreetingSpec, sharedTypes = [Style])
class GreetingTask extends AbstractTask {
    @Input String who
    Class styleType() { Style }
    @Output String message
    void doBuild() {
        assert getClass().classLoader == Thread.currentThread().contextClassLoader
        message = Greeting.text(who)
    }
}

abstract class JarBuilder extends AbstractTask {
    Product pack(String name, Class... types) {
        def jar = file(name)
        new JarOutputStream(jar.newOutputStream()).withCloseable { output ->
            for (type in types) {
                output.putNextEntry(new JarEntry(type.name.replace('.', '/') + '.class'))
                output.write(module.project.scriptBytecode.classBytes(type.classLoader, type.name))
                output.closeEntry()
            }
        }
        Product.newProduct(jar)
    }
}

@Task
class HelperJar extends JarBuilder {
    @Output Product jar
    void doBuild() { jar = pack("helper.jar", Greeting) }
}

@Task
class TaskJar extends JarBuilder {
    @Output ProductsProvider jars
    void doBuild() {
        def main = pack("tasks.jar", GreetingTask, GreetingSpec, Style)
        jars = new ProductsProvider(this, [main, module.getTask("helper").output])
    }
}

tasks.register("helper", HelperJar)
tasks.register("jar", TaskJar) { depends("helper") }
