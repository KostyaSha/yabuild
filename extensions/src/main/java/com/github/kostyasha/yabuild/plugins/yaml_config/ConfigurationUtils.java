package com.github.kostyasha.yabuild.plugins.yaml_config;

import com.github.kostyasha.yabuild.exceptions.YABuildException;
import groovy.yaml.YamlSlurper;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ConfigurationUtils {
    private ConfigurationUtils() {}

    public static Map<String, Object> readYaml(String yaml) {
        return asMap(new YamlSlurper().parseText(yaml), "YAML document");
    }

    /** Loads a named parameter profile for use by a build script. */
    public static Map<String, Object> readProfile(File entry, String profile) throws IOException {
        var profiles = new LinkedHashMap<String, Object>();
        var directory = entry.getAbsoluteFile().getParentFile().toPath();
        for (String relative : ConfigurationReader.readIncludes(entry, List.of())) {
            var file = directory.resolve(relative);
            var yaml = Files.readString(file);
            if (yaml.lines().allMatch(line -> line.isBlank() || line.stripLeading().startsWith("#"))) {
                continue;
            }
            try {
                merge(profiles, readYaml(yaml));
            } catch (RuntimeException error) {
                throw new YABuildException("Could not read parameters from " + file, error);
            }
        }
        return deepResolve(profiles, profile);
    }

    public static Map<String, Object> deepResolve(Map<String, Object> profiles, String profile) {
        return resolve(profiles, profile, new LinkedHashSet<>());
    }

    private static Map<String, Object> resolve(Map<String, Object> profiles, String name, Set<String> visiting) {
        if (!visiting.add(name)) {
            throw new YABuildException("Cyclic profile inheritance: " + String.join(" => ", visiting) + " => " + name);
        }
        if (!profiles.containsKey(name)) throw new YABuildException("Unknown parameter profile '" + name + "'");
        Map<String, Object> settings = asMap(profiles.get(name), "Profile '" + name + "'");
        Object parents = settings.remove("extends");
        Map<String, Object> result = new LinkedHashMap<>();
        if (parents != null) {
            for (Object parent : parents instanceof List<?> list ? list : List.of(parents)) {
                if (!(parent instanceof String parentName)) {
                    throw new YABuildException("Expected a parent profile name in '" + name + "'");
                }
                merge(result, resolve(profiles, parentName, visiting));
            }
        }
        merge(result, settings);
        visiting.remove(name);
        return result;
    }

    private static void merge(Map<String, Object> target, Map<String, Object> overrides) {
        overrides.forEach((key, value) -> {
            if (target.get(key) instanceof Map<?, ?> previous && value instanceof Map<?, ?> next) {
                Map<String, Object> combined = asMap(previous, key);
                merge(combined, asMap(next, key));
                target.put(key, combined);
            } else {
                target.put(key, value);
            }
        });
    }

    private static Map<String, Object> asMap(Object value, String context) {
        if (!(value instanceof Map<?, ?> map)) {
            throw new YABuildException(context + " must be a mapping");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        map.forEach((key, item) -> {
            if (!(key instanceof String name)) {
                throw new YABuildException(context + " requires string keys");
            }
            result.put(name, item);
        });
        return result;
    }
}
