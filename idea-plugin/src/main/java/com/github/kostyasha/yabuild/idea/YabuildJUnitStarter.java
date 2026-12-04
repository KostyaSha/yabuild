package com.github.kostyasha.yabuild.idea;

import com.intellij.rt.junit.JUnitStarter;

import java.util.Arrays;

/** Starts IDEA's JUnit runner with the output roots prepared by YABuild. */
public final class YabuildJUnitStarter {
    static final String SUITE_PROPERTY = "yabuild.idea.junit.suite";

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
        JUnitStarter.main(args);
    }
}
