package com.github.kostyasha.yabuild.idea;

import com.intellij.rt.junit.JUnitStarter;

import java.io.IOException;
import java.net.URL;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.regex.Pattern;

/** Starts IDEA's JUnit runner with the output roots prepared by YABuild. */
public final class YabuildJUnitStarter {
    static final String SUITE_PROPERTY = "yabuild.idea.junit.suite";
    static final String EXCLUDE_IMPLICIT_VINTAGE = "yabuild.idea.junit.excludeImplicitVintage";
    private static final String ENGINE_SERVICE = "META-INF/services/org.junit.platform.engine.TestEngine";
    private static final Pattern VINTAGE_JAR = Pattern.compile("junit-vintage-engine(?:-.*)?\\.jar");

    private YabuildJUnitStarter() {}

    public static void main(String[] args) {
        String suite = System.getProperty(SUITE_PROPERTY);
        if (suite != null && Arrays.stream(args).anyMatch(arg -> arg.equals("-junit5") || arg.equals("-junit6"))) {
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                if (arg.startsWith("@") && !arg.startsWith("@@") && !arg.startsWith("@w@") && !arg.startsWith("@name")) {
                    args[i] = "@" + suite;
                    break;
                }
            }
        }
        var thread = Thread.currentThread();
        var original = thread.getContextClassLoader();
        try {
            if (Boolean.getBoolean(EXCLUDE_IMPLICIT_VINTAGE) && original != null) {
                // IDEA can add engines after patching JavaParameters based on its wider project model.
                thread.setContextClassLoader(new ClassLoader(original) {
                    @Override public Enumeration<URL> getResources(String name) throws IOException {
                        var resources = super.getResources(name);
                        if (!ENGINE_SERVICE.equals(name)) return resources;
                        return Collections.enumeration(Collections.list(resources).stream()
                                .filter(resource -> !isVintageService(resource)).toList());
                    }
                });
            }
            JUnitStarter.main(args);
        } finally {
            thread.setContextClassLoader(original);
        }
    }

    static boolean isVintageJar(String name) { return VINTAGE_JAR.matcher(name).matches(); }

    private static boolean isVintageService(URL resource) {
        String location = resource.toExternalForm();
        int end = location.indexOf("!/");
        return end >= 0 && isVintageJar(location.substring(location.lastIndexOf('/', end) + 1, end));
    }
}
