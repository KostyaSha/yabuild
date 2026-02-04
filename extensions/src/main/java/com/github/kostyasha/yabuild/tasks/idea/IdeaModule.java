package com.github.kostyasha.yabuild.tasks.idea;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;


public class IdeaModule implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private List<IdeaDependency> deps = new ArrayList<>();

    private List<IdeaModuleSource> sources = new ArrayList<>();

    String sourceLevel;
    private String name;

    public String getSourceLevel() {
        return sourceLevel;
    }

    public IdeaModule setSourceLevel(String sourceLevel) {
        this.sourceLevel = sourceLevel;
        return this;
    }

    public List<IdeaDependency> getDeps() {
        return deps;
    }

    public IdeaModule setDeps(List<IdeaDependency> deps) {
        this.deps = deps;
        return this;
    }

    public List<IdeaModuleSource> getSources() {
        return sources;
    }

    public IdeaModule setSources(List<IdeaModuleSource> sources) {
        this.sources = sources;
        return this;
    }

    public String getName() {
        return name;
    }

    public IdeaModule setName(String name) {
        this.name = name;
        return this;
    }
}
