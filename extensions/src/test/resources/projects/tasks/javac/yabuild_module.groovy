package projects.tasks.javac


import com.github.kostyasha.yabuild.tasks.java.JavacTask
import com.github.kostyasha.yabuild.tasks.PrintInputTask
import com.github.kostyasha.yabuild.tasks.ScriptedTask


tasks.register('javac', JavacTask) {
    sources = productsBuilder().includeDir("src/main/java")
}

tasks.register("printJavac", ScriptedTask) {
    exec = {
        callTask(PrintInputTask) {
            input = callTask(JavacTask) {
                sources = productsBuilder().includeDir("src/main/java")
            }
        }
    }
}
