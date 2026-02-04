package com.github.kostyasha.yabuild.utils;


import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URL;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;

/**
 * Like ServiceLoader, but provides only Classes.
 */
public class ExtensionFinder {
    private ExtensionFinder() {
    }

    private static final String PREFIX = "META-INF/yabuild/";

    public static <T> Set<Class<? extends T>> findExtensions(Class<T> cl) {
        return findExtensions(cl, Thread.currentThread().getContextClassLoader());
    }

    public static <T> Set<Class<? extends T>> findExtensions(Class<T> cl, ClassLoader classLoader) {
        HashSet<Class<? extends T>> classes = new HashSet<>();
        String fullName = PREFIX + cl.getName();
        try {
            Enumeration<URL> configs = ClassLoader.getSystemResources(fullName);
            while (configs.hasMoreElements()) {
                URL url = configs.nextElement();
                for (String clName : parse(url)) {
                    Class<?> aClass = classLoader.loadClass(clName);
//                    if (aClass instanceof Class<T>) {
                        classes.add((Class<T>) aClass);
//                    } else {
//                        throw new YABuildException("Class " + clName + " is not a subclass of " + cl);
//                    }
                }
            }
        } catch (IOException | ClassNotFoundException e) {
            throw new RuntimeException(e);
        }
        return classes;
    }

    public static Set<String> parse(URL url) throws IOException {
        Set<String> strings = new HashSet<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(url.openStream()))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (!line.isEmpty() && !line.startsWith("#")) {
                    strings.add(line);
                }
            }
        }
        return strings;
    }

}
