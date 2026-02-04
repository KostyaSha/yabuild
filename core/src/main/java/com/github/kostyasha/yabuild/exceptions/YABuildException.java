package com.github.kostyasha.yabuild.exceptions;

/**
 * Root of all tool exception.
 * Each exception may/should provide details.
 */
public class YABuildException extends RuntimeException {
    public YABuildException(Throwable t) {
        super(t);
    }

    public YABuildException(String s, Throwable t) {
        super(s, t);
    }

    public YABuildException(String s) {
        super(s);
    }
}
