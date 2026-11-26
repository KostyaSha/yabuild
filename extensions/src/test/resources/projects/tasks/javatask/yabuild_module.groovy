package projects.tasks.javatask

import com.github.kostyasha.yabuild.tasks.java.JavaTask
import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask

tasks.register("deps", MavenRepoTask) {
    artifacts = Arrays.asList(
            "commons-io:commons-io:2.18.0"
    )
}

tasks.register("javatask", JavaTask) {
    classpath = [tasks.named("deps")]
    taskClass = "com.github.kostyasha.yabuild.test.SomeTask"
    sources = productsBuilder().includeDir("src/main/java")
}
