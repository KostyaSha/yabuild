package com.github.kostyasha.yabuild.api;

import com.github.kostyasha.yabuild.api.io.Product;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

public class TaskState implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    Integer taskVersion;
    private Map<String, String> implementationClasses;
    private String implementationStrategy;

    public String getImplementationStrategy() {
        return implementationStrategy;
    }

    public void setImplementationStrategy(String strategy) {
        implementationStrategy = strategy;
    }

    public Map<String, String> getImplementationClasses() {
        return implementationClasses;
    }

    public void setImplementationClasses(Map<String, String> classes) {
        implementationClasses = classes;
    }

    final Map<String, Object> inputs = new HashMap<>();

    Object output;

    public Integer getTaskVersion() {
        return taskVersion;
    }

    public void setTaskVersion(int taskVersion) {
        this.taskVersion = taskVersion;
    }

    public Object getInput(String fieldName) {
        return inputs.get(fieldName);
    }

    public void putInput(String fieldName, Object value) {
        inputs.put(fieldName, value);
    }

    public void putOutput(Object output) {
        this.output = output;
    }

    public Object getOutput() {
        return output;
    }

    /**
     * Verify that output files was not modified locally between runs.
     */
    public ChangeStatus getOutputChangeStatus() {
        return getOutputChangeStatus(null);
    }

    public ChangeStatus getOutputChangeStatus(Consumer<String> explain) {
        if (output instanceof Collection cl) {
            for (Object o : cl) {
                if (o instanceof Product pr) {
                    if (!pr.getSrcFile().exists()) {
                        // fast check
                        if (explain != null) explain.accept("Output '" + pr.getDst() + "' is missing.");
                        return ChangeStatus.CHANGED;
                    }
                    if (pr.isChanged()) {
                        if (explain != null) explain.accept("Output '" + pr.getDst() + "' differs from the saved fingerprint.");
                        return ChangeStatus.CHANGED;
                    }
                }
            }
        }
        // TODO review logic
        return ChangeStatus.UPTODATE;
    }
}
