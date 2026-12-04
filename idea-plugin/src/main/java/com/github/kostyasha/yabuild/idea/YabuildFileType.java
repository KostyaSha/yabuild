package com.github.kostyasha.yabuild.idea;

import com.intellij.icons.AllIcons;
import com.intellij.lang.Language;
import com.intellij.openapi.fileTypes.LanguageFileType;
import org.jetbrains.annotations.NotNull;

import javax.swing.Icon;

public final class YabuildFileType extends LanguageFileType {
    static final Language LANGUAGE = new Language("YABuild") {};
    public static final YabuildFileType INSTANCE = new YabuildFileType();

    private YabuildFileType() {
        super(LANGUAGE);
    }

    @Override public @NotNull String getName() { return "YABuild"; }
    @Override public @NotNull String getDescription() { return "YABuild configuration"; }
    @Override public @NotNull String getDefaultExtension() { return "groovy"; }
    @Override public Icon getIcon() { return AllIcons.Toolwindows.ToolWindowBuild; }
}
