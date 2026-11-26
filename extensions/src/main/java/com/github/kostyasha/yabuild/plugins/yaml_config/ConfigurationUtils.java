package com.github.kostyasha.yabuild.plugins.yaml_config;

import com.github.kostyasha.yabuild.exceptions.YABuildException;
import groovy.yaml.YamlSlurper;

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

    public static Map<String, Object> deepResolve(Map<String, Object> profiles, String profile) {
        return resolve(profiles, profile, new LinkedHashSet<>());
    }

    private static Map<String, Object> resolve(Map<String, Object> profiles, String name, Set<String> visiting) {
        if (!visiting.add(name)) {
            throw new YABuildException("Cyclic profile inheritance: " + String.join(" => ", visiting) + " => " + name);
        }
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
