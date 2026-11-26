import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

tasks {
    jvmJar("jar") {
        source = "src/main/kotlin"
        resources = listOf("src/main/resources")
        classpathFile = "target/yabuild/runtime.classpath"
        kotlinCompilerClasspathFile = "target/yabuild/runtime.classpath"
        val jars = listOf("//core:jar")
        depends(jars)
        moduleJars = jars
    }
}
