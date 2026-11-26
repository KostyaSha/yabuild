package com.github.kostyasha.yabuild.tasks.java;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.utils.ArchiveUtils;
import com.github.kostyasha.yabuild.utils.ProductUtils;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Creates .jar archive for specified files.
 */
@Task(JarTaskSpec.class)
public class JarTask extends AbstractTask {
    @Input(required = false)
    ProductsProvider classes;

    @Input(required = false)
    ProductsProvider sources;

    @Input(required = false)
    String sourceScope;

    @Input
    String name;

    @Output
    Product jar;

    @Override
    public boolean isAlwaysRun() {
        return sourceScope != null;
    }

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        try {
            build();
        } catch (IOException e) {
            throw new YABuildException(e);
        }
    }

    protected void build() throws YABuildException, IOException {
        logln("Creating " + name + " jar archive...");

        final File jarfile = file(name + ".jar");
        final File srcfile = file(name + "-src.jar");
        var scope = sourceScope == null ? null : getModule().sourceScope(sourceScope);
        List<Product> entries = classes == null ? List.of() : classes.get();
        if (scope != null) {
            var combined = new LinkedHashMap<String, Product>();
            entries.forEach(product -> combined.putIfAbsent(product.getDst(), product));
            appendDirectories(combined, scope.getResources());
            entries = List.copyOf(combined.values());
        }
        writeJar(entries, jarfile);
        final HashMap<Object, Object> meta = new HashMap<>();
        var sourceEntries = new LinkedHashMap<String, Product>();
        if (sources != null) {
            sources.get().forEach(product -> sourceEntries.put(product.getDst(), product));
        } else if (scope != null) {
            appendDirectories(sourceEntries, scope.getSources());
        }
        if (!sourceEntries.isEmpty()) {
            writeJar(List.copyOf(sourceEntries.values()), srcfile);
            meta.put("src", srcfile.getAbsolutePath());
        }

        jar = Product.newProduct(jarfile, meta);
        jar.fingerprint();
    }

    private void appendDirectories(LinkedHashMap<String, Product> entries, List<String> directories)
            throws YABuildException {
        for (String path : directories) {
            File directory = getModule().dir(path);
            if (directory.isDirectory()) {
                ProductUtils.expandDir(directory).forEach(product -> entries.putIfAbsent(product.getDst(), product));
            }
        }
    }

    public static void writeJar(List<Product> entries, File output) throws IOException, YABuildException {
        ArchiveUtils.zip(entries, output);
    }
}
