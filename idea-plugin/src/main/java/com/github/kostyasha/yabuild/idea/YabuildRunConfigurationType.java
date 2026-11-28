package com.github.kostyasha.yabuild.idea;

import com.intellij.execution.configurations.RunConfiguration;
import com.intellij.execution.configurations.SimpleConfigurationType;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.NotNullLazyValue;
import org.jetbrains.annotations.NotNull;

public final class YabuildRunConfigurationType extends SimpleConfigurationType {
    public YabuildRunConfigurationType() {
        super("YABuildRunConfiguration", "YABuild", "Run YABuild tasks",
                NotNullLazyValue.createConstantValue(AllIcons.Toolwindows.ToolWindowBuild));
    }

    @Override
    public @NotNull RunConfiguration createTemplateConfiguration(@NotNull Project project) {
        return new YabuildRunConfiguration(project, this);
    }
}
