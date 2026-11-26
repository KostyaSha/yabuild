package com.github.kostyasha.yabuild.plugins.toml;

import com.github.kostyasha.yabuild.dsl.DependencyCatalog;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.tasks.maven.MavenArtifact;
import org.tomlj.Toml;
import org.tomlj.TomlArray;
import org.tomlj.TomlTable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class TomlDependencyCatalog implements DependencyCatalog {
    private final Path file;
    private final Map<String, String> libraries;
    private final Map<String, List<String>> bundles;

    static TomlDependencyCatalog read(Path path) {
        Path file = path.toAbsolutePath().normalize();
        try {
            var document = Toml.parse(file);
            if (document.hasErrors()) {
                throw new YABuildException("Invalid TOML catalog " + file + ": " + document.errors());
            }
            return new TomlDependencyCatalog(file, document);
        } catch (IOException | IllegalArgumentException e) {
            throw new YABuildException("Cannot load TOML catalog " + file + ": " + e.getMessage(), e);
        }
    }

    private TomlDependencyCatalog(Path file, TomlTable document) {
        this.file = file;
        var versions = section(document, "versions");
        Map<String, String> coordinates = new LinkedHashMap<>();
        for (var entry : section(document, "libraries").entrySet()) {
            String key = "libraries." + entry.getKey();
            Object value = entry.getValue();
            String coordinate = value instanceof TomlTable table ? coordinate(table, versions, key) : string(value, key);
            try {
                MavenArtifact.parseLib(coordinate);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(key + ": " + e.getMessage(), e);
            }
            coordinates.put(entry.getKey(), coordinate);
        }
        libraries = Map.copyOf(coordinates);

        Map<String, List<String>> groups = new LinkedHashMap<>();
        for (var entry : section(document, "bundles").entrySet()) {
            String key = "bundles." + entry.getKey();
            if (!(entry.getValue() instanceof TomlArray array)) {
                throw new IllegalArgumentException(key + " must be an array of library aliases");
            }
            List<String> group = new ArrayList<>();
            for (int i = 0; i < array.size(); i++) {
                String member = string(array.get(i), key);
                String artifact = libraries.get(member);
                if (artifact == null) {
                    throw new IllegalArgumentException(key + " refers to unknown library '" + member + "'");
                }
                group.add(artifact);
            }
            groups.put(entry.getKey(), List.copyOf(group));
        }
        bundles = Map.copyOf(groups);
    }

    private static String coordinate(TomlTable entry, Map<String, Object> versions, String key) {
        String module;
        Object declaredModule = entry.get("module");
        if (declaredModule != null) {
            module = string(declaredModule, key + ".module");
            if (module.split(":", -1).length != 2 || entry.contains("group") || entry.contains("name")) {
                throw new IllegalArgumentException(key + ".module must be a single group:artifact pair");
            }
        } else {
            module = string(entry.get("group"), key + ".group") + ":" + string(entry.get("name"), key + ".name");
            if (module.split(":", -1).length != 2) {
                throw new IllegalArgumentException(key + " group and name must form a single group:artifact pair");
            }
        }
        Object version = entry.get("version");
        if (version instanceof TomlTable reference && reference.keySet().equals(Set.of("ref"))) {
            String alias = string(reference.get("ref"), key + ".version.ref");
            version = versions.get(alias);
            if (version == null) {
                throw new IllegalArgumentException(key + " refers to unknown version '" + alias + "'");
            }
        }
        String value = string(version, key + ".version");
        if (value.contains(":")) {
            throw new IllegalArgumentException(key + ".version must be a single Maven version");
        }
        return module + ":" + value;
    }

    private static Map<String, Object> section(TomlTable document, String name) {
        Object section = document.get(name);
        if (section == null) {
            return Map.of();
        }
        if (section instanceof TomlTable table) {
            Map<String, Object> entries = new LinkedHashMap<>();
            table.entrySet().forEach(entry -> entries.put(entry.getKey(), entry.getValue()));
            return entries;
        }
        throw new IllegalArgumentException("[" + name + "] must be a table");
    }

    private static String string(Object value, String key) {
        if (value instanceof String text && !text.isBlank()) {
            return text;
        }
        throw new IllegalArgumentException(key + " must be a non-empty string");
    }

    @Override
    public String library(String alias) {
        String coordinate = libraries.get(alias);
        if (coordinate == null) {
            throw new YABuildException("Unknown library '" + alias + "' in " + file);
        }
        return coordinate;
    }

    @Override
    public List<String> bundle(String alias) {
        List<String> coordinates = bundles.get(alias);
        if (coordinates == null) {
            throw new YABuildException("Unknown bundle '" + alias + "' in " + file);
        }
        return coordinates;
    }
}
