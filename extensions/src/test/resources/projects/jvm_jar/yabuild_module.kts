import com.github.kostyasha.yabuild.tasks.jvm.fatJar
import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

tasks {
    jvmJar("library") {
        source = "code/Hello.java"
        resources = listOf("assets")
        release = "11"
        jarName = "library.jar"
    }
    jvmJar("extras") {
        sources(listOf("code/First.java", "code/Second.java"))
        jarName = "extras.jar"
    }
    fatJar("bundle") {
        depends("library", "extras")
        moduleJars = listOf("library", "extras")
        archives = listOf("external.jar")
        jarName = "application.jar"
        mainClass = "Hello"
        manifestAttributes = mapOf("Implementation-Title" to "Test application")
    }
}
