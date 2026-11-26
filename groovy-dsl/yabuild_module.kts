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
        javaOptions = listOf("-proc:none")
        moduleJars = listOf("//core:jar", "//:runtime-deps")
        depends(moduleJars)
    }
}
