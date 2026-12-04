const test = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');
const { Events } = require('../src/cli');
const { Build, buildLogText, taskTree } = require('../src/model');

test('keeps split UTF-8 and validates the first and last records', () => {
    const records = [{ type: 'protocol', version: 1 }, { type: 'message', text: 'Привет\n世界' }];
    const result = [];
    const events = new Events(record => result.push(record));
    for (const byte of Buffer.from(records.map(record => JSON.stringify(record) + '\n').join(''))) {
        events.push(Buffer.from([byte]));
    }
    events.finish();
    assert.deepEqual(result, records);
    const bad = new Events(() => {});
    assert.throws(() => bad.push(Buffer.from('{"type":"protocol","version":2}\n')), /Unsupported/);
    events.push(Buffer.from('{"type":'));
    assert.throws(() => events.finish(), /Incomplete/);
});

test('keeps identically named tasks under their own modules and root', () => {
    const { root, tasks } = taskTree('/tmp/sample', ['//:check', '//lib/api:check', '//lib:check']);
    assert.equal(root.label, 'sample');
    assert.equal(root.children[0], tasks.get('//:check'));
    const lib = root.children[1];
    assert.equal(lib.children[0].children[0], tasks.get('//lib/api:check'));
    assert.equal(lib.children[1], tasks.get('//lib:check'));
});

test('interleaved messages and results update the corresponding build row', () => {
    const build = new Build('parallel');
    for (const task of ['//:slow', '//:fast', '//:slow']) build.accept({ type: 'message', task, text: task });
    build.accept({ type: 'finished', task: '//:fast', result: 'SUCCESS' });
    build.accept({ type: 'finished', task: '//:slow', result: 'FAIL' });
    assert.deepEqual(build.root.children.map(row => [row.status, row.logs]), [
        ['FAIL', ['//:slow', '//:slow']], ['SUCCESS', ['//:fast']]
    ]);
});

test('input checks appear in the task log with their status and one reason', () => {
    const build = new Build('//:consumer');
    const base = { type: 'inputPrepared', task: '//:consumer' };
    const row = build.accept({ ...base, field: 'files',
        text: "Prepared input 'files' — CHANGED: contents changed for 'first.txt'" });
    build.accept({ ...base, field: 'name', text: "Prepared input 'name' — UPTODATE" });
    build.accept({ ...base, field: 'olderCli' });
    assert.deepEqual(row.logs, [
        "Prepared input 'files' — CHANGED: contents changed for 'first.txt'",
        "Prepared input 'name' — UPTODATE",
        "Prepared input 'olderCli'"
    ]);
});

test('build errors use linkable file and line syntax in both logs', () => {
    const root = path.resolve('workspace');
    const build = new Build('//tests:test', { fsPath: root });
    const event = {
        type: 'message', task: '//tests:test',
        text: 'Failed (declared at tests and tools/yabuild_module.kts:23): java.io.IOException: Command exit code: 1',
        declaration: { file: 'tests and tools/yabuild_module.kts', line: 23 }
    };
    const file = path.resolve(root, event.declaration.file);
    const text = 'Failed (declared at ' + file + ' on line 23): java.io.IOException: Command exit code: 1';
    assert.deepEqual(build.accept(event).logs, [text]);
    assert.equal(buildLogText(event, root), text);
    assert.equal(buildLogText({ ...event, declaration: undefined }, root), event.text);
});

test('build rows use declarations from their own invocation, including rows created during loading', () => {
    const build = new Build('//:consumer');
    const dependency = build.accept({ type: 'progress', task: '//sub:task', detail: 'Preparing' });
    const included = { file: '/project/sub/shared.groovy', line: 5 };
    const root = { file: '/project/yabuild_module.kts', line: 10 };
    build.setTasks(new Map([['//sub:task', { source: included }], ['//:task', { source: root }]]));
    build.accept({ type: 'finished', task: '//sub:task', result: 'SUCCESS' });
    assert.equal(dependency.source, included);
    assert.equal(build.accept({ type: 'progress', task: '//:task', detail: 'Running' }).source, root);
    assert.equal(build.accept({ type: 'finished', task: '//:unknown', result: 'FAIL' }).source, undefined);
    assert.equal(build.root.source, undefined);
});

test('a dependency row targets its own module and build folder even without a declaration', () => {
    const build = new Build('//:consumer', '/workspace/first');
    const other = new Build('//:consumer', '/workspace/second');
    const event = { type: 'finished', task: '//lib:test', result: 'FAIL' };
    const row = build.accept(event);
    const otherRow = other.accept(event);
    build.setTasks(new Map([['//lib:test', {}]]));
    assert.deepEqual(build.targetForRow(row), { root: '/workspace/first', task: '//lib:test' });
    assert.equal(build.targetForRow(otherRow), undefined);
    assert.equal(build.targetForRow(build.root), undefined);
    const nested = build.accept({ ...event, task: '//lib:test:[inner]' });
    assert.equal(build.targetForRow(nested), undefined);
});

test('nests JUnit output by task and keeps only the leaf selector for reruns', () => {
    const root = '/workspace/sample';
    const build = new Build('tests', root);
    build.setTasks(new Map([['//:test', {}], ['//lib:test', {}]]));
    const accept = (kind, fields) => build.accept({ type: 'test', task: '//:test', kind, ...fields });
    const suite = accept('STARTED', { id: 'group', name: 'Group', suite: true });
    const testNode = accept('STARTED', { id: 'leaf', parentId: 'group', name: 'Example', selector: '[test:example]' });
    const other = accept('STARTED', { task: '//lib:test', id: 'leaf', name: 'Example' });
    accept('OUTPUT', { id: 'leaf', text: 'first\n' });
    accept('FAILED', { id: 'leaf', text: 'failure', details: 'stack\ntrace' });
    accept('FINISHED', { id: 'leaf' });
    accept('FINISHED', { id: 'group' });
    accept('RUN_FINISHED', {});
    assert.deepEqual(suite.children, [testNode]);
    assert.equal(suite.status, 'FAIL');
    assert.equal(testNode.status, 'FAIL');
    assert.equal(other.status, 'Running');
    assert.deepEqual(testNode.logs, ['first\n', 'stack\ntrace\n']);
    assert.deepEqual(other.logs, []);
    assert.deepEqual(build.targetForTest(testNode), { root, task: '//:test', testId: '[test:example]' });
    assert.equal(build.targetForTest(suite), undefined);
});
