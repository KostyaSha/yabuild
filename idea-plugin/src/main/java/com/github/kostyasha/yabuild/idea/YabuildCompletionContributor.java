package com.github.kostyasha.yabuild.idea;

import com.intellij.codeInsight.completion.CompletionContributor;
import com.intellij.codeInsight.completion.CompletionParameters;
import com.intellij.codeInsight.completion.CompletionResultSet;
import com.intellij.codeInsight.completion.CompletionType;
import com.intellij.codeInsight.completion.PlainPrefixMatcher;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class YabuildCompletionContributor extends CompletionContributor {
    @Override
    public void fillCompletionVariants(@NotNull CompletionParameters parameters, @NotNull CompletionResultSet result) {
        if (parameters.getCompletionType() != CompletionType.BASIC) return;
        var file = parameters.getOriginalFile();
        if (!YabuildScript.supports(file)) return;
        boolean kotlin = YabuildScript.isKotlinConfig(file.getName());
        var script = YabuildScript.of(file);
        int offset = parameters.getOffset();
        var token = script.tokenAt(Math.max(0, offset - 1));

        boolean insideString = token != null && token.string() && token.start() < offset;
        if (script.isTaskReference(token, offset)) {
            String prefix = insideString
                    ? token.text().substring(1, Math.min(offset, token.end()) - token.start())
                    : result.getPrefixMatcher().getPrefix();
            var matching = result.withPrefixMatcher(new PlainPrefixMatcher(prefix));
            for (String task : YabuildEditorSymbols.taskReferences(file, script)) {
                String insertion = insideString ? task : "\"" + task + "\"";
                matching.addElement(LookupElementBuilder.create(insertion).withPresentableText(task)
                        .withLookupString(task).withTypeText("YABuild task"));
            }
            result.stopHere();
            return;
        }
        if (insideString) return;

        String text = file.getText();
        int line = text.lastIndexOf('\n', Math.max(0, offset - 1)) + 1;
        boolean importing = text.substring(Math.min(line, offset), offset).stripLeading().startsWith("import ");
        if (importing || script.isTaskClassArgument(offset)) {
            YabuildEditorSymbols.taskClasses().forEach((name, qualified) -> {
                String insertion = qualified + (kotlin && !importing ? "::class" : "");
                result.addElement(LookupElementBuilder.create(insertion).withPresentableText(name)
                        .withLookupString(name).withTypeText("YABuild task type"));
            });
            if (!kotlin) result.stopHere();
            return;
        }
        if (kotlin) return;
        var owner = script.taskBlock(offset);
        if (owner == null) {
            for (String name : YabuildEditorSymbols.DSL.keySet()) {
                result.addElement(LookupElementBuilder.create(name).withTypeText("YABuild DSL"));
            }
        } else {
            for (String name : List.of("depends", "description", "group", "isolation", "task")) {
                result.addElement(LookupElementBuilder.create(name).withTypeText("YABuild DSL"));
            }
            for (String name : YabuildEditorSymbols.inputs(file, script, owner)) {
                result.addElement(LookupElementBuilder.create(name).withTypeText("Task input"));
            }
        }
    }
}
