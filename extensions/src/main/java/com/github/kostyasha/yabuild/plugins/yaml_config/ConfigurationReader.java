package com.github.kostyasha.yabuild.plugins.yaml_config;

import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ConfigurationReader {
    private static final Pattern INCLUDE = Pattern.compile("^\\s*#include\\s+(['\"])(.+?)\\1\\s*$");

    private ConfigurationReader() {}

    public static List<String> readIncludes(File entry, List<String> ancestors) throws IOException {
        Path file = entry.toPath().toAbsolutePath().normalize();
        Path root = file.getParent();
        Set<String> ordered = new LinkedHashSet<>();
        Set<String> visiting = new LinkedHashSet<>(ancestors);
        collect(file, root, visiting, ordered);
        return List.copyOf(ordered);
    }

    private static void collect(Path file, Path root, Set<String> visiting, Set<String> ordered) throws IOException {
        String name = root.relativize(file).toString();
        if (ordered.contains(name)) return;
        if (!visiting.add(name)) {
            throw new YABuildException("Cyclic dependency found " + String.join(" => ", visiting) + " => " + name);
        }
        for (String line : Files.readAllLines(file)) {
            Matcher include = INCLUDE.matcher(line);
            if (include.matches()) {
                collect(file.resolveSibling(include.group(2)).normalize(), root, visiting, ordered);
            }
        }
        visiting.remove(name);
        ordered.add(name);
    }
}
