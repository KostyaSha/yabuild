import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

tasks {
    jvmJar("jar") {
        source = "src/main/java"
        resources = listOf("src/main/resources")
        classpathFile = "target/yabuild/runtime.classpath"
        javaOptions = listOf("-proc:none")
        val jars = listOf("//core:jar")
        depends(jars)
        moduleJars = jars
    }
}
