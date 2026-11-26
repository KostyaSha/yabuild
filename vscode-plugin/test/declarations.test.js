const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs/promises');
const path = require('node:path');
const os = require('node:os');
const { indexDeclarations, fileStamp } = require('../src/declarations');

test('maps synced tasks to editor lines in included and module scripts', async t => {
    const root = await fs.mkdtemp(path.join(os.tmpdir(), 'yabuild-lenses-'));
    t.after(() => fs.rm(root, { recursive: true, force: true }));
    const included = path.join(root, 'shared.groovy');
    const module = path.join(root, 'yabuild_module.kts');
    await fs.writeFile(included, '// shared');
    await fs.writeFile(module, '// kotlin');
    const tasks = new Map(['//one:check', '//two:check', '//:check', '//:missing', '//:invalid'].map(id => [id, {}]));
    const files = await indexDeclarations(root, tasks, {
        '//one:check': { file: 'shared.groovy', line: 2 },
        '//two:check': { file: included, line: 2 },
        '//:check': { file: module, line: 1 },
        '//:missing': { file: 'absent.groovy', line: 1 },
        '//:invalid': { file: module, line: 0 }
    });
    assert.deepEqual(tasks.get('//one:check').source, { file: included, line: 1, stamp: files.get(included).stamp });
    assert.deepEqual(tasks.get('//two:check').source, tasks.get('//one:check').source);
    assert.deepEqual(tasks.get('//:check').source, { file: module, line: 0, stamp: files.get(module).stamp });
    assert.equal(tasks.get('//:missing').source, undefined);
    assert.equal(files.size, 2);
    assert.deepEqual(files.get(included).lines.get(1), ['//one:check', '//two:check']);
    assert.deepEqual(files.get(module).lines.get(0), ['//:check']);
    assert.equal((await indexDeclarations(root, tasks)).size, 0);
    await fs.appendFile(included, '\n// edit');
    assert.notEqual(await fileStamp(included), files.get(included).stamp);
});
