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
    }

    setTasks(tasks) {
        this.tasks = tasks;
        for (const row of this.rows.values()) row.source = tasks.get(row.label)?.source;
    }

    targetForRow(row) {
        if (row && this.rows.get(row.label) === row && this.tasks?.has(row.label)) return { root: this.uri, task: row.label };
    }

    accept(event) {
        if (!event.task || !['progress', 'inputPrepared', 'message', 'finished'].includes(event.type)) return;
        let row = this.rows.get(event.task);
        if (!row) {
            row = { label: event.task, kind: 'result', status: 'Running', logs: [], source: this.tasks?.get(event.task)?.source };
            this.rows.set(event.task, row);
            this.root.children.push(row);
        }
        const text = buildLogText(event, this.uri?.fsPath);
        if (text !== undefined) row.logs.push(text);
        if (event.type === 'progress') row.status = event.detail;
        if (event.type === 'finished') {
            row.status = event.result;
            row.finished = true;
        }
        return row;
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
}

module.exports = { taskTree, Build, buildLogText };
