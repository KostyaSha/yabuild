package com.github.kostyasha.yabuild.graph;

import com.github.kostyasha.yabuild.utils.TaskPathResolver;

import java.util.Objects;

/**
 * For graph nodes we need unique task ids.
 * It's fullpath = project path + task name.
 */
public class GraphTaskNode {
    final String taskName;
    final String modulePath;

    public GraphTaskNode(String modulePath, String taskName) {
        this.taskName = taskName;
        this.modulePath = modulePath;
    }

    public static GraphTaskNode newTaskDescriptor(String modulePath, String taskName) {
        return new GraphTaskNode(modulePath, taskName);
    }

    public static GraphTaskNode newTaskVertexdepends(String modulePath, String depends) {
        if (depends.contains(":")) {
            return TaskPathResolver.fromTaskPath(depends);
        }

        // then we depend on itself project task
        return new GraphTaskNode(modulePath, depends);
    }

    public String getTaskName() {
        return taskName;
    }

    public String getModulePath() {
        return modulePath;
    }

    public String getFullPath() {
        return modulePath + ":" + taskName;
    }


    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder("TaskVertex{");
        sb.append("taskName='").append(taskName).append('\'');
        sb.append(", modulePath='").append(modulePath).append('\'');
        sb.append('}');
        return sb.toString();
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) return true;
        if (object == null || getClass() != object.getClass()) return false;
        GraphTaskNode vertex = (GraphTaskNode) object;
        return Objects.equals(taskName, vertex.taskName) && Objects.equals(modulePath, vertex.modulePath);
    }

    @Override
    public int hashCode() {
        return Objects.hash(taskName, modulePath);
    }
}
