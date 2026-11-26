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
        moduleJars = listOf("//core:jar", "//:core-deps", "//:kotlin-deps")
        depends(moduleJars)
        kotlinCompilerJars = listOf("//:core-deps", "//:kotlin-deps")
        depends(kotlinCompilerJars)
    }
}
