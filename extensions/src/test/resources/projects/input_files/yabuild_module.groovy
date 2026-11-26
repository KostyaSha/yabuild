package projects.input_files

import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.exceptions.YABuildException

description = "module description"

tasks.register("task1", InputFileTask) {
    description = "On fly task"

    inputFiles = productsBuilder().includeDir("src/files")
    otherFiles = productsBuilder().includeDir("src/files")
}

@Task
class InputFileTask extends AbstractTask {
    @Input(required = false)
    public ProductsProvider inputFiles

    @Input
    public IncrementalProductsProvider otherFiles

    @Override
    void doBuild() throws YABuildException, InterruptedException {
        logln("Module path: ${module.path}")
        logln("Module description: ${module.description}")
        logln("Task name : ${this.taskName}")
        logln("Task Description: ${this.description}")
        inputFiles.get().forEach { p -> logln(p.toString()) }
        logln("Hashing products!")
        inputFiles.get().forEach { p -> p.fingerprint() }
        inputFiles.get().forEach { p -> logln(p.toString()) }
    }
}
