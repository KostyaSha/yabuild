package projects.tasks.javatask

import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.tasks.java.JavaTask
import com.github.kostyasha.yabuild.tasks.maven.MavenRepoTask

tasks.register("deps", MavenRepoTask) {
    artifacts = Arrays.asList(
            "com.squareup.okhttp3:okhttp:4.12.0:jar"
    )
}

tasks.register("javatask", JavaTask) {
//    depends("deps")
    classpath = Arrays.asList(
            tasks.named("deps"),
            Product.newProduct(new File("../core/target/core-1.0-SNAPSHOT.jar"))
    )
    taskClass = "com.github.kostyasha.yabuild.test.SomeTask"
    sources = productsBuilder().includeDir("src/main/java")
}
