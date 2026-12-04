package com.github.kostyasha.yabuild.idea;

import com.intellij.openapi.project.Project;
import org.jetbrains.kotlin.idea.core.script.k2.configurations.KotlinScriptService;
import org.jetbrains.kotlin.idea.core.script.k2.definitions.ScriptDefinitionsModificationTracker;

import java.nio.file.Path;

public final class YabuildKotlinScriptRefresh implements YabuildScriptClasspath.Listener {
    private final Project project;

    public YabuildKotlinScriptRefresh(Project project) {
        this.project = project;
    }

    @Override
    public void classpathChanged(Path root) {
        if (project.isDisposed()) return;
        ScriptDefinitionsModificationTracker.getInstance(project).incModificationCount();
        // Clear stale script libraries that share binaries but were registered without sources.
        KotlinScriptService.getInstance(project).scheduleReloadOpenScripts();
    }
}
