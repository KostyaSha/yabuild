const path = require('node:path');

function isProjectScript(root, file) {
    const relative = path.relative(root, file);
    if (path.isAbsolute(relative) || relative.split(path.sep).some(part =>
        ['..', 'target', '.yabuild', '.git', 'node_modules'].includes(part))) return false;
    return /\.(groovy|kts|yaml|yml)$/.test(relative);
}

// A burst of edits schedules one refresh. If a build is still running when the
// timer expires, the next idle notification consumes the pending request.
class SyncQueue {
    constructor(isBusy, sync) {
        this.isBusy = isBusy;
        this.sync = sync;
    }

    request() {
        this.pending = true;
        clearTimeout(this.timer);
        this.timer = setTimeout(() => {
            this.timer = undefined;
            this.idle();
        }, 400);
    }

    idle() {
        if (this.pending && !this.timer && !this.isBusy()) {
            this.pending = false;
            this.sync();
        }
    }

    clear() {
        clearTimeout(this.timer);
        this.timer = undefined;
        this.pending = false;
    }
}

module.exports = { isProjectScript, SyncQueue };
