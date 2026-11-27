package com.github.kostyasha.yabuild.tasks.java;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.DirectoryProvider;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.util.List;

import static com.github.kostyasha.yabuild.utils.ProductUtils.copySmart;

@Task(SyncSpec.class)
public class SyncTask extends AbstractTask {
    @Input
    ProductsProvider from;

    @Input
    DirectoryProvider to;

    @Output
    List<Product> out;

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        out = copySmart(from.get(), to.get(), this, true);
    }
}
