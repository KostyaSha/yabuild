import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

tasks {
    jvmJar("jar") {
        source = "src/main/java"
        javaOptions = listOf("-proc:none")
        moduleJars = listOf("//:test-deps")
        depends(moduleJars)
    }
}
