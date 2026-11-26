import com.github.kostyasha.yabuild.tasks.jvm.junit
import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

sourceScopes {
    main {
        java("src/main/java")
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
        moduleJars = listOf("//core:jar", "//:core-deps", "//:groovy-deps", "//:test-deps")
        depends(moduleJars)
    }
    val testJars = listOf("//groovy-dsl:jar", "//core:jar", "//:core-deps", "//:groovy-deps", "//:test-deps")
    junit("test") {
        fromScope("test")
        moduleJars = listOf("jar") + testJars
        depends(moduleJars)
        javaOptions = listOf("-proc:none")
    }
}
