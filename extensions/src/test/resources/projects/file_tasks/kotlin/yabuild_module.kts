import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.tasks.java.sync
import com.github.kostyasha.yabuild.tasks.zip

tasks {
    zip("archive") {
        from = listOf(Product.newProduct(file("docs/guide.txt"), "guide.txt"))
        name = "guide"
    }
    sync("dist") {
        from = listOf(task("archive"))
        to = dir("output")
    }
}
