const path = require('node:path');
const { stat } = require('node:fs/promises');

async function fileStamp(file) {
    try {
        const info = await stat(file, { bigint: true });
        if (info.isFile()) return info.mtimeNs + ':' + info.size;
    } catch (error) {
        // A missing or unreadable script can still have runnable tasks in the tree.
        if (!['ENOENT', 'ENOTDIR', 'EACCES', 'EPERM'].includes(error.code)) throw error;
    }
}

async function indexDeclarations(root, tasks, declarations) {
    const files = new Map();
    for (const id of tasks.keys()) {
        const source = declarations?.[id];
        if (!source?.file || typeof source.file !== 'string' || !Number.isSafeInteger(source.line) || source.line < 1) continue;
        const file = path.resolve(root, source.file);
        if (!files.has(file)) files.set(file, { lines: new Map() });
        const lines = files.get(file).lines;
        const line = source.line - 1;
        if (!lines.has(line)) lines.set(line, []);
        lines.get(line).push(id);
    }
    for (const [file, entry] of files) {
        entry.stamp = await fileStamp(file);
        if (!entry.stamp) {
            files.delete(file);
            continue;
        }
        for (const [line, ids] of entry.lines) {
            for (const id of ids) tasks.get(id).source = { file, line, stamp: entry.stamp };
        }
    }
    return files;
}

module.exports = { indexDeclarations, fileStamp };
