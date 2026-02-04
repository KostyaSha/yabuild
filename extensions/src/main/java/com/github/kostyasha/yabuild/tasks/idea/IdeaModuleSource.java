package com.github.kostyasha.yabuild.tasks.idea;

import java.io.Serializable;
import java.util.List;
import java.util.Set;

public class IdeaModuleSource implements Serializable {
    // like in IDEA module settings
    public enum Type {
        SOURCES,
        TESTS,
        RESOURCES,
        TEST_RESOURCES,
        EXCLUDE
    }

    private final List<String> strings;
    private final Type type;

    public IdeaModuleSource(List<String> strings, Type type) {
        this.strings = strings;
        this.type = type;
    }

    public List<String> getStrings() {
        return strings;
    }

    public Type getType() {
        return type;
    }
}
