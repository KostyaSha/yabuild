package com.github.kostyasha.yabuild.test;

import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.extension.AnnotatedElementContext;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.io.TempDirFactory;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

public class TempDirResourcesFactory implements TempDirFactory {
    @Override
    public Path createTempDirectory(AnnotatedElementContext elementContext,
                                    ExtensionContext extensionContext) throws Exception {


        File rootDir = new File("target/junit/").getAbsoluteFile();
        rootDir.mkdirs();
        final Path tempDir = Files.createTempDirectory(rootDir.toPath(), extensionContext.getRequiredTestMethod().getName());

        TestResources annotation = elementContext.getAnnotatedElement().getAnnotation(TestResources.class);
        if (annotation != null) {
            File srcDir = new File("src/test/resources/" + annotation.subdir());
            if (!srcDir.exists()) {
                throw new IllegalStateException("TestResources subdir " + srcDir.getName() + " does not exist");
            }
            // A fixture opened in the IDE may already have local incremental state.
            FileUtils.copyDirectory(srcDir, tempDir.toFile(), file -> !file.getName().equals(".yabuild"));
        }

        return tempDir;
    }
}
