package com.github.kostyasha.yabuild.test.asserts;

import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.api.AbstractTask;
import org.assertj.core.api.AbstractAssert;
import org.assertj.core.api.Assertions;

import java.util.Collection;
import java.util.List;

public class BuildOrderAssert extends AbstractAssert<BuildOrderAssert, Collection<AbstractTask>> {
    protected BuildOrderAssert(Collection<AbstractTask> tasks) {
        super(tasks, BuildOrderAssert.class);
    }

    public static BuildOrderAssert assertThat(final Collection<AbstractTask> actual) {
        return new BuildOrderAssert(actual);
    }

    public BuildOrderAssert orderByPaths(Collection<String> result) {
        final List<String> list = actual.stream().map(AbstractTask::getFullPath).toList();
        objects.assertEqual(this.info, list, result);
        return this;
    }

    public BuildOrderAssert allResults(TaskResult taskResult) {
        Assertions.assertThat(actual).allMatch(task -> task.getResult().equals(taskResult));
        return this;
    }
}
