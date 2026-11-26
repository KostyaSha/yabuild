import com.github.kostyasha.yabuild.tasks.idea.IdeaModuleTask
import com.github.kostyasha.yabuild.tasks.jvm.jar
import com.github.kostyasha.yabuild.tasks.jvm.jvmJar

sourceScopes {
    main {
        java("production/java")
        kotlin("production/kotlin")
        resources("production/config")
    }
    test {
        java("verification/java")
    }
}

include("scopes.groovy")

tasks {
    jvmJar("mainJar") {
        fromScope("main")
        jarName = "main.jar"
    }
    jvmJar("checksJar") {
        fromScope("integrationTest")
        jarName = "checks.jar"
    }
    jar("legacyJar") {
        fromScope("main")
        name("legacy")
    }
    register("ideaLayout", IdeaModuleTask::class)
}
