package com.github.kostyasha.testrunner;

/** Events emitted by a framework adapter in a test process. */
public record TestEvent(Kind kind, String id, String parentId, String name, boolean suite, String value, String extra) {
    public enum Kind { STARTED, FINISHED, FAILED, SKIPPED, OUTPUT }
}
