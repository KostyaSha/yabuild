import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

sourceScopes {
    main {
        kotlin("src/main/kotlin")
        resources("src/main/resources")
    }
}

tasks {
    jvmJar("jar") {
        fromScope("main")
        classpathFile = "target/yabuild/runtime.classpath"
        kotlinCompilerClasspathFile = "target/yabuild/runtime.classpath"
        val jars = listOf("//core:jar")
        depends(jars)
        moduleJars = jars
    }
}
