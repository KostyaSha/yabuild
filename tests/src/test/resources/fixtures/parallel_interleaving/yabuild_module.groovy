// Scheduler test: hold the workers until their peer and early inputs are ready. Requires two workers.
package projects.parallel

import com.github.kostyasha.yabuild.api.*
import com.github.kostyasha.yabuild.api.io.StringProvider
import com.github.kostyasha.yabuild.dsl.Task
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class Signals {
    static final bothRunning = new CountDownLatch(2)
    static final localPrepared = new CountDownLatch(1)
    static final fastPrepared = new CountDownLatch(1)

    static void await(CountDownLatch signal) {
        assert signal.await(10, TimeUnit.SECONDS)
    }
}

@Task(version = 1)
class Producer extends AbstractTask {
    @Output String output

    @Override boolean isAlwaysRun() { true }

    void doBuild() {
        progress('waiting for peer')
        log(taskName, ' fragment')
        Signals.bothRunning.countDown()
        Signals.await(Signals.bothRunning)
        Signals.await(taskName == 'fast' ? Signals.localPrepared : Signals.fastPrepared)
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
        if (producers.empty) {
            Signals.await(Signals.bothRunning)
            Signals.localPrepared.countDown()
        } else {
            assert producers.first().task.output == 'fast'
            Signals.fastPrepared.countDown()
        }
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
