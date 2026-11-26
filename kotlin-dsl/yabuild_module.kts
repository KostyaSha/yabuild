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
        moduleJars = listOf("//core:jar", "//:runtime-deps")
        depends(moduleJars)
        kotlinCompilerJars = listOf("//:runtime-deps")
    }
}
