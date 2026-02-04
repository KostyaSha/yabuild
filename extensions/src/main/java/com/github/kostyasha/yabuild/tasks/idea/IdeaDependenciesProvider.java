package com.github.kostyasha.yabuild.tasks.idea;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.api.TaskInstancesDependency;
import com.github.kostyasha.yabuild.api.io.InputProvider;
import com.github.kostyasha.yabuild.api.io.field.change.FieldChange;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class IdeaDependenciesProvider implements TaskInstancesDependency,
        InputProvider<List<IdeaDependency>>,
        FieldChange,
        Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    List<IdeaDependency> deps = new ArrayList<>();

    @Override
    public List<IdeaDependency> get() throws YABuildException {
        return deps;
    }

    public void addIdeaDependency(IdeaDependency dep) {
        deps.add(dep);
    }

    @Override
    public List<TaskInstance> getTaskInstances() {
        return deps.stream()
                .filter(id -> id instanceof IdeaLibDependency)
                .map(id -> (IdeaLibDependency) id)
                .flatMap(ild -> ild.getTaskInstances().stream())
                .collect(Collectors.toCollection(ArrayList::new));
    }

    public ChangeStatus isChanged(Object oldProvider) throws YABuildException {
        if (oldProvider == null) {
            return ChangeStatus.NEW;
        }
        if (!(oldProvider instanceof IdeaDependenciesProvider)) {
            return ChangeStatus.CHANGED;
        }

        IdeaDependenciesProvider idp = (IdeaDependenciesProvider) oldProvider;
        if (deps.size() != idp.get().size()) {
            return ChangeStatus.CHANGED;
        }

        // TODO compare
        return ChangeStatus.CHANGED;
    }

    @Override
    public void onTaskInitialize() throws YABuildException {
        for (IdeaDependency id : deps) {
            if (id instanceof IdeaLibDependency ild) {
                ild.libs.build();
            }
        }
    }

    @Override
    public ChangeStatus processChange(Object newValue, Object oldValue, String fieldName) throws YABuildException {
        if (newValue instanceof IdeaDependenciesProvider idp) {
            return idp.isChanged(oldValue);
        }

        return null;

//        throw new IllegalStateException("Unmatched class: " + newValue + " for :" + fieldName);
    }
}
