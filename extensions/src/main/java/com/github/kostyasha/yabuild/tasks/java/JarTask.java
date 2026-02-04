package com.github.kostyasha.yabuild.tasks.java;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.utils.ArchiveUtils;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;

/**
 * Creates .jar archive for specified files.
 */
@Task
public class JarTask extends AbstractTask {
    @Input(required = false)
    ProductsProvider classes;

    @Input(required = false)
    ProductsProvider sources;

    @Input
    String name;

    @Output
    Product jar;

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
        ArchiveUtils.zip(classes.get(), jarfile);
        final HashMap<Object, Object> meta = new HashMap<>();
        if (!sources.isEmpty()) {
            ArchiveUtils.zip(classes.get(), srcfile);
            meta.put("src", srcfile.getAbsolutePath());
        }

        jar = Product.newProduct(jarfile, meta);
        jar.fingerprint();
    }
}
