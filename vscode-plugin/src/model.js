const path = require('node:path');

function taskTree(directory, paths) {
    const root = { label: path.basename(directory) || directory, kind: 'root', id: directory, children: [] };
    const modules = new Map();
    const tasks = new Map();
    for (const fullPath of paths) {
        const match = /^\/\/(.*?):(.+)$/.exec(fullPath);
        if (!match) throw new Error('Invalid YABuild task path: ' + fullPath);
        let parent = root;
        let prefix = '';
        for (const name of match[1].split('/').filter(Boolean)) {
            prefix += '/' + name;
            if (!modules.has(prefix)) {
                const module = { label: name, kind: 'module', id: 'module:' + prefix, children: [] };
                modules.set(prefix, module);
                parent.children.push(module);
            }
            parent = modules.get(prefix);
        }
        const task = { label: match[2], kind: 'task', id: fullPath };
        tasks.set(fullPath, task);
        parent.children.push(task);
    }
    return { root, tasks };
}

// Each task has a stable row, even when concurrent workers interleave their events.
class Build {
    constructor(title, uri) {
        this.uri = uri;
        this.root = { label: title, kind: 'build', status: 'Running', children: [] };
        this.rows = new Map();
        this.tests = new Map();
    }

    setTasks(tasks) {
        this.tasks = tasks;
        for (const row of this.rows.values()) row.source = tasks.get(row.label)?.source;
    }

    targetForRow(row) {
        if (row && this.rows.get(row.label) === row && this.tasks?.has(row.label)) return { root: this.uri, task: row.label };
    }

    targetForTest(node) {
        if (node?.selector && this.tests.get(node.id) === node && this.tasks?.has(node.task)) {
            return { root: this.uri, task: node.task, testId: node.selector };
        }
    }

    accept(event) {
        if (!event.task || !['progress', 'inputPrepared', 'message', 'finished', 'test'].includes(event.type)) return;
        let row = this.rows.get(event.task);
        if (!row) {
            row = { id: 'result:' + event.task, label: event.task, kind: 'result', status: 'Running',
                logs: [], source: this.tasks?.get(event.task)?.source };
            this.rows.set(event.task, row);
            this.root.children.push(row);
        }
        if (event.type === 'test') return this.acceptTest(row, event);
        const text = buildLogText(event, this.uri?.fsPath);
        if (text !== undefined) row.logs.push(text);
        if (event.type === 'progress') row.status = event.detail;
        if (event.type === 'finished') {
            row.status = event.result;
            row.finished = true;
        }
        return row;
    }

    acceptTest(row, event) {
        const key = id => JSON.stringify([event.task, id]);
        if (event.kind === 'RUN_FINISHED') {
            for (const test of this.tests.values()) {
                if (test.task === event.task && test.status === 'Running') test.status = 'Interrupted';
            }
            if (event.text) row.logs.push(event.text);
            return row;
        }
        if (!event.id) return;
        const id = key(event.id);
        if (event.kind === 'STARTED') {
            const parent = this.tests.get(key(event.parentId));
            const test = { id, task: event.task, label: event.name, selector: event.selector,
                kind: event.suite ? 'suite' : 'test', logs: [], status: 'Running', parent };
            this.tests.set(id, test);
            (parent || row).children ??= [];
            (parent || row).children.push(test);
            return test;
        }
        const test = this.tests.get(id);
        if (!test) return;
        const text = testLogText(event);
        if (text) test.logs.push(text);
        if (event.kind === 'FAILED') {
            for (let node = test; node; node = node.parent) node.status = 'FAIL';
        } else if (event.kind === 'SKIPPED') {
            test.status = 'Skipped';
        } else if (event.kind === 'FINISHED' && test.status === 'Running') {
            test.status = 'SUCCESS';
        }
        return test;
    }

    interrupt(status) {
        for (const row of this.rows.values()) {
            if (!row.finished) row.status = status;
        }
        for (const test of this.tests.values()) {
            if (test.status === 'Running') test.status = status;
        }
    }
}

function testLogText(event) {
    if (event.kind === 'OUTPUT') return event.text;
    if (event.kind === 'FAILED' || event.kind === 'SKIPPED') {
        const text = event.details || event.text;
        return text && (text.endsWith('\n') ? text : text + '\n');
    }
}

function buildLogText(event, directory) {
    if (event.type === 'message') {
        const source = event.declaration;
        if (!directory || typeof source?.file !== 'string' || !source.file ||
            !Number.isSafeInteger(source.line) || source.line < 1) return event.text;
        const location = path.resolve(directory, source.file) + ' on line ' + source.line;
        const declaredAt = /\(declared at .+?:\d+\)(?=:)/;
        return declaredAt.test(event.text)
            ? event.text.replace(declaredAt, () => '(declared at ' + location + ')')
            : event.text + ' (' + location + ')';
    }
    if (event.type === 'inputPrepared') return event.text ?? "Prepared input '" + event.field + "'";
    if (event.type === 'test' && event.kind === 'RUN_FINISHED') return event.text;
}

module.exports = { taskTree, Build, buildLogText, testLogText };
