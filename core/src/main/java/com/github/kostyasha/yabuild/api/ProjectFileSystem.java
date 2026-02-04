package com.github.kostyasha.yabuild.api;

import java.io.File;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;


/**
 * FileSystem where root is Project.
 * TODO for easy relative resolve of complex module paths.
 */
public class ProjectFileSystem {
    private final File projectRoot;
    final FileSystem fileSystem;

    public ProjectFileSystem(File projectRoot) {
        this.projectRoot = projectRoot;
        fileSystem = FileSystems.getDefault();
    }

}
