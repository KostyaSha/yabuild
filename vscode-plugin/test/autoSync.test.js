const test = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');
const { SyncQueue, isProjectScript } = require('../src/autoSync');

test('watches project and included scripts within the chosen root', () => {
    const root = path.resolve('project');
    for (const name of ['yabuild_project.groovy', 'module/yabuild_module.kts', 'shared/tasks.groovy', 'shared/tasks.yml']) {
        assert.ok(isProjectScript(root, path.resolve(root, name)));
    }
    for (const name of ['../neighbor/script.groovy', '.yabuild/foo.kts', 'module/target/generated.groovy', 'src/Main.java']) {
        assert.equal(isProjectScript(root, path.resolve(root, name)), false);
    }
});

test('coalesces a burst of edits and waits for an active command', t => {
    t.mock.timers.enable({ apis: ['setTimeout'] });
    let busy = true, calls = 0;
    const queue = new SyncQueue(() => busy, () => { calls++; });
    queue.request();
    t.mock.timers.tick(300);
    queue.request();
    queue.idle();
    t.mock.timers.tick(500);
    assert.equal(calls, 0);
    busy = false;
    queue.idle();
    queue.idle();
    assert.equal(calls, 1);
    queue.request();
    t.mock.timers.tick(300);
    queue.request();
    t.mock.timers.tick(200);
    assert.equal(calls, 1);
    t.mock.timers.tick(200);
    assert.equal(calls, 2);
    queue.request();
    queue.clear();
    t.mock.timers.tick(1000);
    queue.idle();
    assert.equal(calls, 2);
});
