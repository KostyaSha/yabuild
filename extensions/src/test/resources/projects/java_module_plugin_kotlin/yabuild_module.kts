import com.github.kostyasha.yabuild.tasks.jvm.applyJava

plugins.applyJava {
    jar.jarName = "configured.jar"
    testJavac.classpathFile = "test.classpath"
    testJavac.javaOptions = listOf("-proc:none")
}
