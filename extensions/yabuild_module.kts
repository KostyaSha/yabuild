import com.github.kostyasha.yabuild.tasks.jvm.junit
import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

sourceScopes {
    main {
        java("src/main/java")
        kotlin("src/main/kotlin")
        resources("src/main/resources")
    }
    test {
        java("src/test/java")
        resources("src/test/resources")
    }
}

tasks {
    jvmJar("jar") {
        fromScope("main")
        javaOptions = listOf("-proc:none")
        moduleJars = listOf("//groovy-dsl:jar", "//kotlin-dsl:jar", "//core:jar", "//:core-deps",
            "//:groovy-deps", "//:kotlin-deps", "//:extensions-deps", "//:test-deps")
        depends(moduleJars)
        kotlinCompilerJars = listOf("//:core-deps", "//:kotlin-deps")
        depends(kotlinCompilerJars)
    }
    val testJars = listOf("//groovy-dsl:jar", "//kotlin-dsl:jar", "//core:jar", "//tests:jar", "//:core-deps",
        "//:groovy-deps", "//:kotlin-deps", "//:extensions-deps", "//:test-deps")
    junit("test") {
        fromScope("test")
        moduleJars = listOf("jar") + testJars
        depends(moduleJars)
        javaOptions = listOf("-proc:none")
    }
}
