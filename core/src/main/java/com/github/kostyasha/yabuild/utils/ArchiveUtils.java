package com.github.kostyasha.yabuild.utils;

import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.exceptions.ProductsProviderException;
import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.archivers.ArchiveInputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.apache.commons.io.IOUtils;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ArchiveUtils {

    public static void zip(List<Product> products, File archive) throws IOException, ProductsProviderException {
        archive.createNewFile();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(archive))) {
            for (Product p : products) {
                ZipEntry e = new ZipEntry(p.getDst());
                out.putNextEntry(e);

                byte[] data = Files.readAllBytes(p.getSrcFile().toPath());
                out.write(data, 0, data.length);

                out.closeEntry();
            }
        }
    }

    public static void gemUnpack(File tarFile, File dest) throws IOException {
        try (TarArchiveInputStream tar = new TarArchiveInputStream(
                new BufferedInputStream(
                        new FileInputStream(tarFile)))) {
            extractor(dest, tar);
        }
    }

    public static void unTarGz(File tarFile, File dest) throws IOException {
//        try (TarArchiveInputStream tar = new TarArchiveInputStream(
//                new BufferedInputStream(
//                        new FileInputStream(tarFile)))) {
        try (
                InputStream is = new BufferedInputStream(new FileInputStream(tarFile));
                InputStream gzi = new GzipCompressorInputStream(is);
                TarArchiveInputStream input = new TarArchiveInputStream(gzi);

        ) {
            extractor(dest, input);
        }
    }

    // https://commons.apache.org/proper/commons-compress/examples.html
    private static void extractor(File dest, ArchiveInputStream<?> ais) throws IOException {
        ArchiveEntry archiveEntry;
        while ((archiveEntry = ais.getNextEntry()) != null) {
            File destPath = new File(dest, archiveEntry.getName());

            if (archiveEntry.isDirectory()) {
                if (!destPath.isDirectory() && !dest.mkdirs()) {
                    throw new IOException("failed to create directory " + destPath);
                }
            } else {
                File parent = destPath.getParentFile();
                if (!parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("failed to create directory " + parent);
                }
                try (OutputStream o = Files.newOutputStream(destPath.toPath())) {
                    IOUtils.copy(ais, o);
                }
//                Files.copy(ais, destPath.toPath());
            }
        }
    }
}
