package com.github.kostyasha.yabuild.test.asserts;

import com.github.kostyasha.yabuild.api.TaskResult;
import com.github.kostyasha.yabuild.api.AbstractTask;
import org.assertj.core.api.AbstractAssert;

public class ResultAssert extends AbstractAssert<ResultAssert, AbstractTask> {

    protected ResultAssert(AbstractTask task) {
        super(task, ResultAssert.class);
    }

    public static ResultAssert assertThat(final AbstractTask actual) {
        return new ResultAssert(actual);
    }

    public ResultAssert result(TaskResult result) {
        objects.assertEqual(this.info, actual.getResult(), result);
        return this;
    }
}
