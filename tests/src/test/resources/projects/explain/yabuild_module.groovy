package projects.explain

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.dsl.Task

@Task(version = 1)
class ReportTask extends AbstractTask {
    @Input ProductsProvider sources
    @Input String mode
    @Output List<Product> reports

    void doBuild() {
        File report = file("report.txt")
        report.text = mode
        reports = [Product.newProduct(report).fingerprint()]
    }
}

tasks.register("report", ReportTask) {
    sources = productsBuilder().includeDir("src")
    mode = "debug"
}
