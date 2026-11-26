import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

tasks {
    jvmJar("jar") {
        source = "src/main/kotlin"
        resources = listOf("src/main/resources")
        classpathFile = "target/yabuild/runtime.classpath"
        kotlinCompilerClasspathFile = "../kotlin-dsl/target/yabuild/runtime.classpath"
        kotlinOptions = listOf("-Xjvm-default=all")
    }
}
