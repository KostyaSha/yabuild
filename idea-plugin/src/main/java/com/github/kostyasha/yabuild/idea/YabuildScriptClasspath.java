package com.github.kostyasha.yabuild.idea;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;
import com.intellij.util.messages.Topic;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class YabuildScriptClasspath {
    public interface Listener {
        void classpathChanged(Path root);
    }

    @Topic.ProjectLevel
    static final Topic<Listener> CHANGED = Topic.create("YABuild script classpath", Listener.class);
    private static final Key<Map<Path, YabuildScriptDistribution>> CLASSPATH = Key.create("yabuild.script.classpath");

    private YabuildScriptClasspath() {}

    static void publish(Project project, Path root, YabuildScriptDistribution distribution) {
        var directory = root.toAbsolutePath().normalize();
        var classpaths = project.getUserData(CLASSPATH);
        if (classpaths == null) {
            classpaths = new ConcurrentHashMap<>();
            project.putUserData(CLASSPATH, classpaths);
        }
        var previous = classpaths.put(directory, distribution);
        if (!distribution.equals(previous)) {
            project.getMessageBus().syncPublisher(CHANGED).classpathChanged(directory);
        }
    }

    static Map<Path, YabuildScriptDistribution> distributions(Project project) {
        var classpaths = project.getUserData(CLASSPATH);
        var distributions = classpaths == null ? new HashMap<Path, YabuildScriptDistribution>() : new HashMap<>(classpaths);
        var base = project.getBasePath();
        if (base != null) {
            distributions.computeIfAbsent(Path.of(base).toAbsolutePath().normalize(),
                    root -> YabuildScriptDistribution.resolve(root, List.of(), false));
        }
        return distributions;
    }
}
