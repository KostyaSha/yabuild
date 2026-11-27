package com.github.kostyasha.yabuild.tasks;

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

@Task(ZipSpec.class)
public class ZipTask extends AbstractTask {

    @Input
    ProductsProvider from;

    @Input
    String name;

    @Output
    Product out;

    @Override
    public boolean isAlwaysRun() {
        var previous = getPreviousState();
        return previous != null && previous.getOutput() instanceof Product zip
                && (!zip.getSrcFile().isFile() || zip.isChanged());
    }

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        logln("Creating " + name + " zip archive...");

        final File zipFile = file(name + ".zip");
        try {
            ArchiveUtils.zip(from.get(), zipFile);
        } catch (IOException e) {
            throw new YABuildException(e);
        }

        out = Product.newProduct(zipFile);
        out.fingerprint();
    }
}
