const vscode = require('vscode');
const { fileStamp } = require('./declarations');

class TaskCodeLenses {
    constructor(context) {
        this.changed = new vscode.EventEmitter();
        this.onDidChangeCodeLenses = this.changed.event;
        this.generation = 0;
        this.files = new Map();
        context.subscriptions.push(this.changed, vscode.languages.registerCodeLensProvider(
            [{ scheme: 'file' }, { scheme: 'vscode-remote' }], this
        ));
    }

    publish(root, files = new Map()) {
        this.root = root;
        this.files = files;
        this.generation++;
        this.changed.fire();
    }

    async currentEntry(document, generation) {
        const uri = document.uri;
        if (uri.scheme !== this.root?.scheme || uri.authority !== this.root.authority) return;
        const entry = this.files.get(uri.fsPath);
        if (entry && entry.stamp === await fileStamp(uri.fsPath) && !document.isDirty && generation === this.generation) {
            return entry;
        }
    }

    async provideCodeLenses(document) {
        const generation = this.generation;
        const entry = await this.currentEntry(document, generation);
        if (!entry) return [];
        const result = [];
        for (const [line, ids] of entry.lines) {
            if (line >= document.lineCount) continue;
            const range = new vscode.Range(line, 0, line, 0);
            for (const id of ids) {
                for (const action of ['Run', 'Debug']) {
                    result.push(new vscode.CodeLens(range, {
                        title: ids.length === 1 ? action : action + ' ' + id,
                        tooltip: action + ' ' + id,
                        command: 'yabuild.' + action.toLowerCase(),
                        arguments: [{ id, declaration: { uri: document.uri.toString(), generation } }]
                    }));
                }
            }
        }
        return result;
    }

    async isCurrent(source) {
        const doc = vscode.workspace.textDocuments.find(document => document.uri.toString() === source.uri);
        return doc && !!await this.currentEntry(doc, source.generation);
    }
}

module.exports = { TaskCodeLenses };
