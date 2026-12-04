const vscode = require('vscode');
const { isProjectScript, SyncQueue } = require('./autoSync');
const { runCli, readTaskState } = require('./cli');
const { fileStamp, indexDeclarations } = require('./declarations');
const { TaskCodeLenses } = require('./codeLenses');
const { taskTree, Build, buildLogText, testLogText } = require('./model');

const icons = { root: 'root-folder', module: 'folder', build: 'tools', result: 'sync', suite: 'beaker', test: 'beaker' };
const resultIcons = { SUCCESS: 'pass', UPTODATE: 'history', FAIL: 'error', Cancelled: 'circle-slash', Skipped: 'debug-step-over' };

function tree(context, id, getModel, isAlwaysRun) {
    const taskIcon = vscode.Uri.joinPath(context.extensionUri, 'media', 'task.svg');
    const markedTaskIcon = vscode.Uri.joinPath(context.extensionUri, 'media', 'task-always-run.svg');
    const changed = new vscode.EventEmitter();
    const view = vscode.window.createTreeView(id, { canSelectMany: id === 'yabuild.build', treeDataProvider: {
        onDidChangeTreeData: changed.event,
        getChildren(node) {
            return node ? node.children || [] : [getModel()?.root].filter(Boolean);
        },
        getTreeItem(node) {
            const state = vscode.TreeItemCollapsibleState;
            const expanded = node.kind === 'root' || node.kind === 'module' || node.kind === 'build';
            const item = new vscode.TreeItem(node.label, node.children?.length
                ? (expanded ? state.Expanded : state.Collapsed) : state.None);
            item.id = node.id;
            item.contextValue = node.source ? node.kind + 'WithSource' : node.kind;
            if (node.kind === 'result' && !getModel()?.targetForRow(node)) item.contextValue = 'taskOutput';
            if (node.selector) item.contextValue = 'testWithSelector';
            const marked = isAlwaysRun(node);
            item.iconPath = marked ? markedTaskIcon : node.kind === 'task' ? taskIcon
                : new vscode.ThemeIcon(resultIcons[node.status] || icons[node.kind]);
            item.description = node.status;
            if (node.kind === 'task' || node.kind === 'root') item.tooltip = marked ? node.id + '\nAlways Run' : node.id;
            if (node.kind === 'build' || node.logs) {
                const id = node.kind === 'result' ? node.label : node.id;
                item.command = { command: 'yabuild.showLog', title: 'Show Output', arguments: id ? [id] : [] };
            }
            return item;
        }
    }});
    context.subscriptions.push(view, changed);
    return { view, refresh: () => changed.fire() };
}

function activate(context) {
    const { window, workspace, commands, debug } = vscode;
    const output = window.createOutputChannel('YABuild');
    const syncLog = window.createOutputChannel('YABuild Sync');
    const taskLog = window.createOutputChannel('YABuild Task');
    let listing, build, selectedLog, active, refreshTimer;
    const tasks = tree(context, 'yabuild.tasks', () => listing, isAlwaysRun);
    const builds = tree(context, 'yabuild.build', () => build, isAlwaysRun);
    const lenses = new TaskCodeLenses(context);
    const jar = context.asAbsolutePath('target/cli/yabuild.jar');
    let watchedRoot, watcher;
    const queue = new SyncQueue(() => !!active, () => execute(watchedRoot, undefined, { automatic: true }));
    context.subscriptions.push(output, syncLog, taskLog, { dispose() {
        watcher?.dispose();
        queue.clear();
        active?.abort();
        clearTimeout(refreshTimer);
    }});

    function register(name, fn) {
        context.subscriptions.push(commands.registerCommand('yabuild.' + name, fn));
    }

    function taskTarget(node) {
        if (node?.kind === 'result') return build?.targetForRow(node);
        if (node && listing?.tasks.get(node.id) === node) return { root: listing.uri, task: node.id };
    }

    function alwaysRunKey(root) {
        return 'yabuild.alwaysRun.' + root.toString();
    }

    function alwaysRunPaths(root) {
        return context.workspaceState.get(alwaysRunKey(root), []);
    }

    function isAlwaysRun(node) {
        const target = taskTarget(node);
        return target && alwaysRunPaths(target.root).includes(target.task);
    }

    function refreshBuild() {
        if (refreshTimer) return;
        refreshTimer = setTimeout(() => {
            refreshTimer = undefined;
            builds.refresh();
        }, 80);
    }

    function rootUri() {
        const saved = context.workspaceState.get('yabuild.root');
        if (saved) {
            const uri = vscode.Uri.parse(saved);
            if (workspace.getWorkspaceFolder(uri)) return uri;
        }
        return workspace.workspaceFolders?.[0]?.uri;
    }

    function scriptChanged(uri) {
        if (watchedRoot && watchedRoot.scheme === uri.scheme && watchedRoot.authority === uri.authority
                && isProjectScript(watchedRoot.fsPath, uri.fsPath)) queue.request();
    }

    function watchProject(initialSync = true) {
        const enabled = workspace.isTrusted && workspace.getConfiguration('yabuild').get('autoSync', false);
        const root = enabled ? rootUri() : undefined;
        if (root?.toString() === watchedRoot?.toString()) return;
        watcher?.dispose();
        queue.clear();
        watchedRoot = root;
        if (!root) return;
        watcher = workspace.createFileSystemWatcher(new vscode.RelativePattern(root, '**/*.{groovy,kts,yaml,yml}'));
        watcher.onDidCreate(scriptChanged);
        watcher.onDidChange(scriptChanged);
        watcher.onDidDelete(scriptChanged);
        if (initialSync) queue.request();
    }

    async function execute(root, task, { debugging = false, automatic = false, rerun = [], testId } = {}) {
        if (active || !root || !workspace.isTrusted || !workspace.getWorkspaceFolder(root)) return;
        const loading = !task && !rerun.length;
        const controller = new AbortController();
        active = controller;
        if (loading) lenses.publish(undefined);
        const log = automatic ? syncLog : output;
        let currentBuild;
        let debugListener;
        let disconnectTimer;
        try {
            await commands.executeCommand('setContext', 'yabuild.busy', true);
            const title = loading ? 'Sync Tasks' : task || rerun.join(', ');
            if (!automatic) {
                currentBuild = build = new Build(title, root);
                selectedLog = undefined;
                taskLog.clear();
                builds.refresh();
            }
            log.clear();
            log.appendLine(title + ' · ' + root.fsPath);
            if (!automatic && !(await workspace.saveAll(false))) throw new Error('Could not save workspace files.');
            if (loading && root.toString() === watchedRoot?.toString()) queue.clear();
            let synced, files;
            async function attach(port) {
                const config = { type: 'java', request: 'attach', name: 'YABuild ' + task, hostName: '127.0.0.1', port };
                debugListener = debug.onDidTerminateDebugSession(session => {
                    if (session.type === 'java' && session.configuration.port === port && session.name === config.name) {
                        // Let a naturally exiting JVM finish flushing its output.
                        disconnectTimer = setTimeout(() => controller.abort(), 500);
                    }
                });
                if (controller.signal.aborted) return;
                if (!(await debug.startDebugging(workspace.getWorkspaceFolder(root), config))) {
                    throw new Error('The Java debugger could not attach.');
                }
            }
            const settings = workspace.getConfiguration('yabuild', root);
            await runCli({
                root: root.fsPath, jar, task, jobs: settings.get('jobs'), explain: settings.get('explain', false),
                signal: controller.signal, attach: debugging ? attach : undefined, rerun, testId, alwaysRun: alwaysRunPaths(root),
                onOutput: line => log.appendLine(line),
                async onEvent(event) {
                    if (event.type === 'tasks') {
                        synced = taskTree(root.fsPath, event.paths);
                        files = await indexDeclarations(root.fsPath, synced.tasks, event.declarations);
                        currentBuild?.setTasks(synced.tasks);
                        if (currentBuild) refreshBuild();
                    }
                    const row = currentBuild?.accept(event);
                    if (row) refreshBuild();
                    const text = buildLogText(event, root.fsPath);
                    if (text !== undefined) {
                        log.appendLine(event.task ? '[' + event.task + '] ' + text : text);
                        if (row && row === selectedLog) taskLog.appendLine(text);
                    } else if (event.type === 'finished') {
                        log.appendLine('[' + event.task + '] ' + event.result);
                    } else if (event.type === 'test' && row && row === selectedLog) {
                        const chunk = testLogText(event);
                        if (chunk) taskLog.append(chunk);
                    }
                }
            });
            if (loading) {
                if (!synced) throw new Error('YABuild returned no task list.');
                await context.workspaceState.update('yabuild.root', root.toString());
                listing = { ...synced, uri: root };
                lenses.publish(root, files);
                tasks.view.message = undefined;
                tasks.refresh();
                watchProject(false);
            }
            if (currentBuild) currentBuild.root.status = 'SUCCESS';
        } catch (error) {
            const cancelled = controller.signal.aborted;
            if (currentBuild) {
                currentBuild.root.status = cancelled ? 'Cancelled' : 'FAIL';
                currentBuild.interrupt(cancelled ? 'Cancelled' : 'Interrupted');
            }
            log.appendLine(cancelled ? 'Cancelled' : error.message);
            if (automatic && !cancelled) {
                tasks.view.message = 'Auto-sync failed. See the YABuild Sync output.';
            } else if (!cancelled) {
                log.show(true);
                void window.showErrorMessage('YABuild: ' + error.message);
            }
        } finally {
            debugListener?.dispose();
            clearTimeout(disconnectTimer);
            builds.refresh();
            await commands.executeCommand('setContext', 'yabuild.busy', false);
            active = undefined;
            queue.idle();
        }
    }

    async function sync() {
        const root = rootUri();
        if (!root) return window.showInformationMessage('Open a workspace folder to sync YABuild tasks.');
        return execute(root);
    }

    async function run(node, debugging) {
        if (active) return;
        if (node?.kind === 'result') {
            const target = build?.targetForRow(node);
            if (!target || !workspace.getWorkspaceFolder(target.root)) return;
            return launch(target.root, target.task, debugging);
        }
        const source = node?.declaration;
        if (source && (!listing || !workspace.getWorkspaceFolder(listing.uri) || !await lenses.isCurrent(source))) return;
        if (!listing || !workspace.getWorkspaceFolder(listing.uri)) await sync();
        if (!listing || active) return;
        let id = typeof node === 'string' ? node : (node || tasks.view.selection[0])?.id;
        if (!listing.tasks.has(id)) id = await window.showQuickPick([...listing.tasks.keys()], { placeHolder: 'Select a YABuild task' });
        if (!id || !listing.tasks.has(id)) return;
        return launch(listing.uri, id, debugging);
    }

    async function launch(root, id, debugging) {
        if (debugging && !vscode.extensions.getExtension('vscjava.vscode-java-debug')) {
            const action = await window.showInformationMessage('Debug Task requires Debugger for Java.', 'Show Extension');
            if (action) await commands.executeCommand('extension.open', 'vscjava.vscode-java-debug');
            return;
        }
        return execute(root, id, { debugging });
    }

    context.subscriptions.push(
        workspace.onDidSaveTextDocument(doc => scriptChanged(doc.uri)),
        workspace.onDidChangeWorkspaceFolders(() => watchProject()),
        workspace.onDidChangeConfiguration(event => {
            if (event.affectsConfiguration('yabuild.autoSync')) watchProject();
        })
    );
    watchProject();
    function setAutoSync(enabled) {
        return workspace.getConfiguration('yabuild').update('autoSync', enabled, vscode.ConfigurationTarget.Workspace);
    }
    register('enableAutoSync', () => setAutoSync(true));
    register('disableAutoSync', () => setAutoSync(false));
    function setExplain(enabled) {
        return workspace.getConfiguration('yabuild').update('explain', enabled, vscode.ConfigurationTarget.Workspace);
    }
    register('enableExplain', () => setExplain(true));
    register('disableExplain', () => setExplain(false));
    register('sync', sync);
    register('chooseFolder', async () => {
        const [root] = await window.showOpenDialog({
            defaultUri: rootUri(), canSelectFolders: true, canSelectFiles: false, canSelectMany: false, openLabel: 'Sync YABuild Tasks'
        }) || [];
        if (!root) return;
        if (!workspace.getWorkspaceFolder(root)) return window.showInformationMessage('Add this folder to the workspace before syncing it.');
        return execute(root);
    });
    register('goToDeclaration', async node => {
        const fromBuild = node?.kind === 'result';
        const current = fromBuild ? build : listing;
        const source = fromBuild ? current?.rows.get(node.label)?.source : current?.tasks.get(node?.id)?.source;
        if (!source) return;
        const fileUri = vscode.Uri.file(source.file);
        const uri = current.uri.scheme === 'file' ? fileUri : current.uri.with({ path: fileUri.path });
        try {
            const doc = await workspace.openTextDocument(uri);
            const stamp = await fileStamp(source.file);
            if (current !== (fromBuild ? build : listing)) return;
            if (doc.isDirty || stamp !== source.stamp || source.line >= doc.lineCount) {
                void window.showInformationMessage(fromBuild ? 'Run the build again to update the declaration location.'
                    : 'Sync tasks to update the declaration location.');
                return;
            }
            const position = new vscode.Position(source.line, 0);
            await window.showTextDocument(doc, { selection: new vscode.Range(position, position) });
        } catch (error) {
            void window.showErrorMessage('Could not open the task declaration: ' + error.message);
        }
    });
    register('run', node => run(node, false));
    register('debug', node => run(node, true));
    register('toggleAlwaysRun', async node => {
        const target = taskTarget(node);
        if (!target) return;
        const paths = alwaysRunPaths(target.root);
        const next = paths.includes(target.task) ? paths.filter(path => path !== target.task) : [...paths, target.task];
        await context.workspaceState.update(alwaysRunKey(target.root), next);
        tasks.refresh();
        builds.refresh();
    });
    register('forceRerun', (node, selection) => {
        if (!build?.targetForRow(node)) return;
        const rows = selection?.includes(node) ? selection : [node];
        const rerun = [...new Set(rows.filter(row => build.targetForRow(row)).map(row => row.label))];
        return execute(build.uri, undefined, { rerun });
    });
    register('rerunTest', node => {
        const target = build?.targetForTest(node);
        if (target) return execute(target.root, target.task, { testId: target.testId });
    });
    register('inspectState', async node => {
        const target = taskTarget(node);
        if (!target || active || !workspace.isTrusted || !workspace.getWorkspaceFolder(target.root)) return;
        const controller = new AbortController();
        active = controller;
        try {
            await commands.executeCommand('setContext', 'yabuild.busy', true);
            const state = await readTaskState({ root: target.root.fsPath, jar, task: target.task, signal: controller.signal });
            if (!state.saved) {
                void window.showInformationMessage('No saved state for ' + target.task + '.');
                return;
            }
            const doc = await workspace.openTextDocument({ language: 'json', content: JSON.stringify(state, null, 2) + '\n' });
            await window.showTextDocument(doc, { preview: true });
        } catch (error) {
            if (!controller.signal.aborted) {
                void window.showErrorMessage('Could not inspect YABuild task state: ' + (error.stderr?.trim() || error.message));
            }
        } finally {
            await commands.executeCommand('setContext', 'yabuild.busy', false);
            active = undefined;
            queue.idle();
        }
    });
    register('stop', () => active?.abort());
    register('showLog', id => {
        const node = build?.rows.get(id) || build?.tests.get(id);
        if (!id) {
            selectedLog = undefined;
            output.show(true);
        } else if (node) {
            selectedLog = node;
            taskLog.replace(node.kind === 'result' && node.logs.length ? node.logs.join('\n') + '\n' : node.logs.join(''));
            taskLog.show(true);
        }
    });
}

module.exports = { activate };
