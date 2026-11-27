package com.github.kostyasha.yabuild.idea;

import com.intellij.execution.filters.Filter;
import com.intellij.execution.filters.LazyFileHyperlinkInfo;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.io.FileUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.regex.Pattern;

final class BuildDeclarationFilter implements Filter, DumbAware {
    private static final Pattern LOCATION = Pattern.compile("\\(declared at (.+?):([1-9][0-9]*)\\):");

    private final Project project;
    private final Path directory;

    BuildDeclarationFilter(Project project, Path directory) {
        this.project = project;
        this.directory = directory;
    }

    @Override
    public @Nullable Result applyFilter(@NotNull String line, int entireLength) {
        var match = LOCATION.matcher(line);
        if (!match.find()) return null;
        try {
            Path file = directory.resolve(match.group(1)).normalize();
            int offset = entireLength - line.length();
            var link = new LazyFileHyperlinkInfo(project, FileUtil.toSystemIndependentName(file.toString()),
                    Integer.parseInt(match.group(2)) - 1, 0);
            return new Result(offset + match.start(1), offset + match.end(2), link);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
