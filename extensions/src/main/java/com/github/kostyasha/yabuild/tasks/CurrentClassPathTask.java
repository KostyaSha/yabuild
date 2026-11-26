package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.io.File;
import java.util.regex.Pattern;

/**
 * return all jars/classes from the current classpath,
 * that could be used as a classpath in other task.
 */
@Task
public class CurrentClassPathTask extends AbstractTask {

    @Input
    public Boolean alwaysRun = true;

    @Output
    ProductsProvider out;

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        final String cp = System.getProperty("java.class.path");
        out = new ProductsProvider(this, expandProducts((Object[]) cp.split(Pattern.quote(File.pathSeparator))));
    }
}
