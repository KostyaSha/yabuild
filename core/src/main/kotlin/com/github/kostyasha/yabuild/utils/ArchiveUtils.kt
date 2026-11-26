package com.github.kostyasha.yabuild.utils

import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.exceptions.ProductsProviderException
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.apache.commons.compress.archivers.ArchiveEntry
import org.apache.commons.compress.archivers.ArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.io.IOUtils

open class ArchiveUtils {
    companion object {
        @Throws(IOException::class, ProductsProviderException::class)
        @JvmStatic
        fun zip(products: MutableList<Product>, archive: File) {
            archive.createNewFile()
            ZipOutputStream(FileOutputStream(archive)).use { out ->
                for (p in products) {
                    val e = ZipEntry(p.dst)
                    out.putNextEntry(e)

                    val data = Files.readAllBytes(p.srcFile.toPath())
                    out.write(data, 0, data.size)

                    out.closeEntry()
                }
            }
        }

        @Throws(IOException::class)
        @JvmStatic
        fun gemUnpack(tarFile: File, dest: File) {
            TarArchiveInputStream(
                BufferedInputStream(
                    FileInputStream(tarFile)
                )
            ).use { tar ->
                extractor(dest, tar)
            }
        }

        @Throws(IOException::class)
        @JvmStatic
        fun unTarGz(tarFile: File, dest: File) {
    //        try (TarArchiveInputStream tar = new TarArchiveInputStream(
    //                new BufferedInputStream(
    //                        new FileInputStream(tarFile)))) {
            BufferedInputStream(FileInputStream(tarFile)).use { `is` ->
                GzipCompressorInputStream(`is`).use { gzi ->
                    TarArchiveInputStream(gzi).use { input ->
                        extractor(dest, input)
                    }
                }
            }
        }

        // https://commons.apache.org/proper/commons-compress/examples.html
        @Throws(IOException::class)
        private fun extractor(dest: File, ais: ArchiveInputStream<*>) {
            var archiveEntry: ArchiveEntry?
            while ((ais.getNextEntry().also { archiveEntry = it }) != null) {
                val destPath = File(dest, archiveEntry!!.getName())

                if (archiveEntry.isDirectory()) {
                    if (!destPath.isDirectory() && !dest.mkdirs()) {
                        throw IOException("failed to create directory " + destPath)
                    }
                } else {
                    val parent = destPath.getParentFile()
                    if (!parent.isDirectory() && !parent.mkdirs()) {
                        throw IOException("failed to create directory " + parent)
                    }
                    Files.newOutputStream(destPath.toPath()).use { o ->
                        IOUtils.copy(ais, o)
                    } //                Files.copy(ais, destPath.toPath());
                }
            }
        }
    }
}
