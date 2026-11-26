import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

sourceScopes {
    main {
        java("src/main/java")
        resources("src/main/resources")
    }
}

tasks {
    jvmJar("jar") {
        fromScope("main")
        classpathFile = "target/yabuild/runtime.classpath"
        javaOptions = listOf("-proc:none")
        val jars = listOf("//core:jar")
        depends(jars)
        moduleJars = jars
    }
}
