package com.github.kostyasha.yabuild.idea;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.openapi.vfs.newvfs.BulkFileListener;
import com.intellij.openapi.vfs.newvfs.events.VFileEvent;
import com.intellij.openapi.vfs.newvfs.events.VFileMoveEvent;
import com.intellij.openapi.vfs.newvfs.events.VFilePropertyChangeEvent;
import com.intellij.util.SingleAlarm;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

final class AutoSync implements AutoCloseable {
    private static final Set<String> IGNORED = Set.of(".git", ".yabuild", "node_modules", "target");

    private final Disposable lifetime = Disposer.newDisposable("YABuild auto sync");
    private final SingleAlarm alarm;
    private boolean waitingForBuild;

    AutoSync(Path root, BooleanSupplier busy, Runnable sync) {
        alarm = new SingleAlarm(() -> {
            waitingForBuild = busy.getAsBoolean();
            if (!waitingForBuild) sync.run();
        }, 400, lifetime, ModalityState.nonModal());
        var fs = LocalFileSystem.getInstance();
        var watch = fs.addRootToWatch(root.toString(), true);
        if (watch != null) Disposer.register(lifetime, () -> fs.removeWatchedRoot(watch));
        ApplicationManager.getApplication().getMessageBus().connect(lifetime).subscribe(
                VirtualFileManager.VFS_CHANGES, new BulkFileListener() {
                    @Override
                    public void after(@NotNull List<? extends VFileEvent> events) {
                        for (var event : events) {
                            if (event.getFileSystem() == fs && affectsScripts(root, event)) {
                                request();
                                return;
                            }
                        }
                    }
                });
    }

    private static boolean affectsScripts(Path root, VFileEvent event) {
        if (event instanceof VFilePropertyChangeEvent change) {
            return change.isRename() && (isScript(root, change.getOldPath()) || isScript(root, change.getNewPath()));
        }
        if (event instanceof VFileMoveEvent move) {
            return isScript(root, move.getOldPath()) || isScript(root, move.getNewPath());
        }
        return isScript(root, event.getPath());
    }

    private static boolean isScript(Path root, String file) {
        Path path = Path.of(file);
        if (path.equals(root.resolve(BuildProcess.WRAPPER_NAME))) return true;
        if (!file.endsWith(".groovy") && !file.endsWith(".kts") && !file.endsWith(".yaml") && !file.endsWith(".yml")) return false;
        if (!path.startsWith(root)) return false;
        for (Path part : root.relativize(path)) {
            if (IGNORED.contains(part.toString())) return false;
        }
        return true;
    }

    void request() {
        alarm.cancelAndRequest();
    }

    void onIdle() {
        if (waitingForBuild) {
            waitingForBuild = false;
            request();
        }
    }

    void clearPending() {
        waitingForBuild = false;
        alarm.cancel();
    }

    @Override
    public void close() {
        Disposer.dispose(lifetime);
    }
}
