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
        classpathFile = "target/yabuild/runtime.classpath"
        kotlinCompilerClasspathFile = "../kotlin-dsl/target/yabuild/runtime.classpath"
        javaOptions = listOf("-proc:none")
        val jars = listOf("//groovy-dsl:jar", "//kotlin-dsl:jar", "//core:jar")
        depends(jars)
        moduleJars = jars
    }
    val testJars = listOf("//groovy-dsl:jar", "//kotlin-dsl:jar", "//core:jar", "//tests:jar")
    registerFromJar("test", "//:buildTools", "selfbuild.BuildTasks\$ModuleTest", inputs = mapOf("moduleJars" to testJars)) {
        depends("jar", testJars)
    }
}
