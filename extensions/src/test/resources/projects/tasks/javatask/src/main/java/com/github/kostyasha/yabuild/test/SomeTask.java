package com.github.kostyasha.yabuild.test;

import org.apache.commons.io.FilenameUtils;

public class SomeTask {
    public SomeTask() {
        if (!"example".equals(FilenameUtils.getBaseName("example.jar"))) {
            throw new IllegalStateException("Unexpected base name");
        }
    }
}
