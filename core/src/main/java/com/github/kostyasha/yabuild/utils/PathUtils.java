package com.github.kostyasha.yabuild.utils;

import java.io.File;
import java.nio.file.Path;

public class PathUtils {

    public static String relativeToParent(File parent, File child) {
        final Path basePath = parent.toPath();
        Path pathRelative = basePath.relativize(child.toPath());
        return pathRelative.toString();
    }
}
