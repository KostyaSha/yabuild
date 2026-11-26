package projects.parallel

import com.github.kostyasha.yabuild.api.*
import com.github.kostyasha.yabuild.api.io.StringProvider
import com.github.kostyasha.yabuild.dsl.Task

@Task(version = 1)
class Producer extends AbstractTask {
    @Output String output

    @Override boolean isAlwaysRun() { true }

    void doBuild() {
        progress('producing output')
        log(taskName, ' fragment')
        logln(' complete')
        output = taskName
    }
}

class ReadyInput extends StringProvider implements TaskInstancesDependency {
    final List<TaskInstance> producers
    int calls

    ReadyInput(String value, List<TaskInstance> producers) {
        super(value)
        this.producers = producers
    }

    List<TaskInstance> getTaskInstances() { producers }

    void onTaskInitialize() {
        assert ++calls == 1
        if (!producers.empty) assert producers.first().task.output == 'fast'
    }
}

class OpaqueInput extends StringProvider {
    final TaskInstance producer

    OpaqueInput(TaskInstance producer) {
        super('opaque')
        this.producer = producer
    }

    void onTaskInitialize() { assert producer.task.output == 'slow' }
}

@Task(version = 1)
class Consumer extends AbstractTask {
    @Input String localValue
    @Input String fastValue
    @Input String slowValue
    @Input String opaqueValue
    void doBuild() { file('result').text = [localValue, fastValue, slowValue, opaqueValue].join(',') }
}

def fast = tasks.register('fast', Producer)
def slow = tasks.register('slow', Producer)
tasks.register('consumer', Consumer) {
    localValue = new ReadyInput('local', [])
    fastValue = new ReadyInput('prepared-fast', [fast])
    slowValue = slow
    opaqueValue = new OpaqueInput(slow)
}
