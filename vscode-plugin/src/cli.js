const fs = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const { spawn, execFile } = require('node:child_process');
const { createInterface } = require('node:readline');
const { StringDecoder } = require('node:string_decoder');
const { setTimeout: delay } = require('node:timers/promises');
const { promisify } = require('node:util');

function javaCommand() {
    return process.env.JAVA_HOME
        ? path.join(process.env.JAVA_HOME, 'bin', process.platform === 'win32' ? 'java.exe' : 'java')
        : 'java';
}

async function readTaskState({ root, jar, task, signal }) {
    const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'yabuild-vscode-state-'));
    try {
        const output = path.join(dir, 'state.json');
        await promisify(execFile)(javaCommand(),
            ['-jar', jar, 'task-state', '-p', root, '--output-file', output, task],
            { cwd: root, signal, windowsHide: true });
        return JSON.parse(await fs.readFile(output, 'utf8'));
    } finally {
        await fs.rm(dir, { recursive: true, force: true, maxRetries: 3 });
    }
}

// EOF is temporary while the CLI is running. A single JSON line or UTF-8 character
// may span multiple reads, including the last read after the child exits.
class Events {
    constructor(emit) {
        this.emit = emit;
        this.decoder = new StringDecoder('utf8');
        this.pending = '';
        this.started = false;
    }

    push(buffer) {
        const lines = (this.pending + this.decoder.write(buffer)).split('\n');
        this.pending = lines.pop();
        for (const line of lines) {
            const event = JSON.parse(line);
            if (!this.started) {
                if (event.type !== 'protocol' || event.version !== 1) throw new Error('Unsupported YABuild event protocol.');
                this.started = true;
            }
            this.emit(event);
        }
    }

    finish() {
        if (!this.started || this.pending + this.decoder.end()) throw new Error('Incomplete YABuild event stream.');
    }
}

async function runCli({ root, jar, task, jobs, explain = false, signal, onEvent, onOutput, attach, rerun = [], alwaysRun = [], testId }) {
    const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'yabuild-vscode-'));
    const eventFile = path.join(dir, 'events.jsonl');
    let file, child, closed;
    const stop = () => child?.kill('SIGKILL');
    try {
        file = await fs.open(eventFile, 'w+');
        signal.throwIfAborted();
        const building = task || rerun.length;
        const args = ['-jar', jar, building ? 'build' : 'list', '-p', root, '--events-file', eventFile];
        if (building) {
            if (jobs != null) args.push('-j', String(jobs));
            if (explain) args.push('--explain');
            if (testId) args.push('--test-id', testId);
            const forced = [...new Set([...alwaysRun, ...rerun])];
            if (forced.length) args.push('--always-run', forced.join(','));
        }
        args.push(...rerun);
        if (task) args.push(task);
        if (attach) args.unshift('-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=127.0.0.1:0');
        child = spawn(javaCommand(), args, { cwd: root, stdio: ['ignore', 'pipe', 'pipe'], windowsHide: true });
        let ended = false, failure, attaching = false;
        child.on('error', error => { failure = error; });
        closed = new Promise(resolve => child.once('close', code => { ended = true; resolve(code); }));
        signal.addEventListener('abort', stop, { once: true });
        for (const stream of [child.stdout, child.stderr]) {
            createInterface({ input: stream, crlfDelay: Infinity }).on('line', line => {
                onOutput(line);
                if (!attach || attaching || signal.aborted) return;
                const match = /^Listening for transport dt_socket at address: (\d+)$/.exec(line);
                if (match) {
                    attaching = true;
                    Promise.resolve().then(() => attach(Number(match[1]))).catch(error => { failure = error; stop(); });
                }
            });
        }
        const batch = [];
        const events = new Events(event => batch.push(event));
        const buffer = Buffer.alloc(64 * 1024);
        async function drain() {
            let bytesRead;
            do {
                ({ bytesRead } = await file.read(buffer, 0, buffer.length, null));
                events.push(buffer.subarray(0, bytesRead));
                for (const event of batch) await onEvent(event);
                batch.length = 0;
            } while (bytesRead === buffer.length);
        }
        while (!ended) {
            await drain();
            if (!ended) await delay(60);
        }
        await drain();
        signal.throwIfAborted();
        if (failure) throw failure;
        const code = await closed;
        if (code !== 0) throw new Error('YABuild exited with code ' + code);
        events.finish();
    } finally {
        signal.removeEventListener('abort', stop);
        if (child && child.exitCode === null && child.signalCode === null) stop();
        await closed;
        await file?.close();
        await fs.rm(dir, { recursive: true, force: true });
    }
}

module.exports = { Events, runCli, readTaskState };
