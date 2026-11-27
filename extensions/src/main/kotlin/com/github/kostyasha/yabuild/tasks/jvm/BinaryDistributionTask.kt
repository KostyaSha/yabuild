package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.dsl.TaskSpec
import com.github.kostyasha.yabuild.dsl.kts.TasksDsl
import com.github.kostyasha.yabuild.tasks.input
import java.io.File
import org.apache.commons.codec.digest.DigestUtils
import org.apache.commons.compress.archivers.zip.UnixStat
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream

fun TasksDsl.binaryDistribution(name: String, configure: BinaryDistributionSpec.() -> Unit): TaskInstance =
    register(name, BinaryDistributionTask::class, BinaryDistributionSpec::class, configure)

class BinaryDistributionSpec(task: TaskInstance) : TaskSpec(task) {
    var from: Any? by input(BinaryDistributionTask::from, null)
    var libraries: Any? by input(BinaryDistributionTask::libraries, null)
    var version by input(BinaryDistributionTask::version, null)

    fun file(path: String): File = checkNotNull(taskInstance.module).file(path)
}

@Task(BinaryDistributionSpec::class)
class BinaryDistributionTask : AbstractTask() {
    @Input
    lateinit var from: ProductsProvider

    @Input
    lateinit var libraries: ProductsProvider

    @Input(required = false)
    var version: String? = null

    @Output
    lateinit var out: List<Product>

    override val isAlwaysRun: Boolean
        get() = (getPreviousState()?.output as? List<*>)?.filterIsInstance<Product>()?.any {
            !it.srcFile.isFile || it.isChanged
        } == true

    override fun doBuild() {
        val archiveName = version?.let { "yabuild-$it-bin.zip" } ?: "yabuild-bin.zip"
        val zip = file(archiveName)
        val files = from.get() + libraries.get().map { Product.newProduct(it.srcFile, "lib/${it.dst}") }
        ZipArchiveOutputStream(zip).use { archive ->
            for (product in files.sortedBy { it.dst }) {
                val entry = ZipArchiveEntry("yabuild/${product.dst}")
                val permissions = if (product.dst == "bin/yabuild") 493 else UnixStat.DEFAULT_FILE_PERM
                entry.unixMode = UnixStat.FILE_FLAG or permissions
                archive.putArchiveEntry(entry)
                if (product.dst == "bin/yabuild.cmd") {
                    val script = product.srcFile.readText().replace("\r\n", "\n").replace("\n", "\r\n")
                    archive.write(script.toByteArray())
                } else {
                    product.srcFile.inputStream().use { it.copyTo(archive) }
                }
                archive.closeArchiveEntry()
            }
        }
        val checksum = file("${zip.name}.sha256")
        val digest = zip.inputStream().use { DigestUtils.sha256Hex(it) }
        checksum.writeText("$digest  ${zip.name}\n")
        out = listOf(zip, checksum).map { Product.newProduct(it).fingerprint() }
    }
}
