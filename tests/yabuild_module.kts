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
        classpathFile = "target/yabuild/runtime.classpath"
        javaOptions = listOf("-proc:none")
        val jars = listOf("//core:jar")
        depends(jars)
        moduleJars = jars
    }
    val testJars = listOf("//groovy-dsl:jar", "//core:jar")
    registerFromJar("test", "//:buildTools", "selfbuild.BuildTasks\$ModuleTest", inputs = mapOf("moduleJars" to testJars)) {
        depends("jar", testJars)
    }
}
