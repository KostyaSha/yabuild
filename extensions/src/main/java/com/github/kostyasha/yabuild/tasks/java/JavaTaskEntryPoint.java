package com.github.kostyasha.yabuild.tasks.java;

/** Standalone launcher used by JavaTask in both the build JVM and a forked JVM. */
public final class JavaTaskEntryPoint {
    private JavaTaskEntryPoint() {}

    public static void main(String[] args) throws ReflectiveOperationException {
        run(args[0]);
    }

    static void run(String name) throws ReflectiveOperationException {
        Class<?> type = Class.forName(name, true, Thread.currentThread().getContextClassLoader());
        Object instance = type.getConstructor().newInstance();
        if (instance instanceof Runnable action) action.run();
    }
}
