package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Task
public class TextTask extends AbstractTask {
    @Input
    String text;

    @Input
    String fileName;

    @Output
    Product out;

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        final File file = file(fileName);
        try {
            if (!file.exists()) {
                FileUtils.touch(file);
            }
            FileUtils.writeStringToFile(file, text, StandardCharsets.UTF_8);
            out = Product.newProduct(file);
        } catch (IOException e) {
            throw new YABuildException(e);
        }
    }
}
