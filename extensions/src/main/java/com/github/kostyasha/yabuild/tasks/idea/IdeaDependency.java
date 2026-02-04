package com.github.kostyasha.yabuild.tasks.idea;

import java.io.Serial;
import java.io.Serializable;

public class IdeaDependency implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private final IdeaLibDependency.Scope scope;
    private final Boolean exported;

    public IdeaDependency(IdeaLibDependency.Scope scope, Boolean exported) {
        this.scope = scope;
        this.exported = exported;
    }

    public enum Scope {
        COMPILE,
        TEST,
        RUNTIME,
        PROVIDED
    }

    public Scope getScope() {
        return scope;
    }

    public Boolean getExported() {
        return exported;
    }
}
