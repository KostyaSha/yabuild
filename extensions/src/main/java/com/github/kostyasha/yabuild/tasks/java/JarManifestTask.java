package com.github.kostyasha.yabuild.tasks.java;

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
import java.util.ArrayList;
import java.util.Map;
import java.util.stream.Collectors;

@Task
public class JarManifestTask extends AbstractTask {
    @Input
    Map<String, String> values;

    @Output
    Product manifest;

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        try {
            final File file = file("META-INF/MANIFEST.MF");
            if (!file.exists()) {
                FileUtils.touch(file);
            }
            final ArrayList<String> lines = new ArrayList<>();
            lines.add("Manifest-Version: 1.0");
            values.forEach((key, value) -> lines.add(key + ": " + value));
            FileUtils.writeStringToFile(file, lines.stream()
                            .collect(Collectors.joining(": ")),
                    StandardCharsets.UTF_8);
            manifest = Product.newProduct(file, "META-INF/MANIFEST.MF");
        } catch (IOException e) {
            throw new YABuildException(e);
        }
    }
}
