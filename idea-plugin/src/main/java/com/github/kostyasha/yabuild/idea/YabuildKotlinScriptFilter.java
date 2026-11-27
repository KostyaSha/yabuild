package com.github.kostyasha.yabuild.idea;

import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.kotlin.idea.core.script.shared.KotlinScriptProcessingFilter;

public final class YabuildKotlinScriptFilter implements KotlinScriptProcessingFilter {
    @Override
    public boolean shouldProcessScript(@NotNull VirtualFile file) {
        return switch (file.getName()) {
            case "yabuild_project.kts", "yabuild_module.kts" -> false;
            default -> true;
        };
    }
}
