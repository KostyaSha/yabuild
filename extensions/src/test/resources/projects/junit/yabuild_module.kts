import com.github.kostyasha.yabuild.tasks.jvm.junit

tasks {
    junit("test") {
        classpathFile = "test.classpath"
        javaOptions = listOf("-proc:none")
    }
}
