package com.github.kostyasha.yabuild.idea;

import com.intellij.openapi.project.Project;
import kotlin.Unit;
import kotlin.script.experimental.api.KotlinType;
import kotlin.script.experimental.api.ScriptCompilationConfiguration;
import kotlin.script.experimental.api.ScriptEvaluationConfiguration;
import kotlin.script.experimental.api.ScriptIdeConfigurationKt;
import kotlin.script.experimental.api.SourceCode;
import kotlin.script.experimental.jvm.JvmDependency;
import kotlin.script.experimental.jvm.JvmScriptCompilationKt;
import kotlin.script.experimental.jvm.JvmScriptingHostConfigurationKt;
import kotlin.sequences.Sequence;
import org.jetbrains.kotlin.scripting.definitions.ScriptDefinition;
import org.jetbrains.kotlin.scripting.definitions.ScriptDefinitionsSource;
import org.jetbrains.kotlin.scripting.resolve.VirtualFileScriptSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static kotlin.script.experimental.api.ScriptCompilationKt.getDisplayName;
import static kotlin.script.experimental.api.ScriptCompilationKt.getFileExtension;
import static kotlin.script.experimental.api.ScriptCompilationKt.getFileNamePattern;
import static kotlin.script.experimental.api.ScriptCompilationKt.getImplicitReceivers;

public final class YabuildKotlinScriptDefinitions implements ScriptDefinitionsSource {
    private static final String DSL_PACKAGE = "com.github.kostyasha.yabuild.dsl.kts.";
    private final Project project;

    public YabuildKotlinScriptDefinitions(Project project) {
        this.project = project;
    }

    @Override
    public Sequence<ScriptDefinition> getDefinitions() {
        var definitions = new ArrayList<ScriptDefinition>();
        YabuildScriptClasspath.distributions(project).entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<Path, YabuildScriptDistribution> entry) ->
                        entry.getKey().getNameCount()).reversed())
                .forEach(entry -> addDefinitions(definitions, entry.getKey(), entry.getValue()));
        addDefinitions(definitions, null, YabuildScriptDistribution.resolve(null, List.of(), false));
        return definitions::iterator;
    }

    private static void addDefinitions(List<ScriptDefinition> definitions, Path root, YabuildScriptDistribution distribution) {
        definitions.add(definition(root, distribution, YabuildScript.KOTLIN_PROJECT, "YABuild Project", "ProjectDsl"));
        definitions.add(definition(root, distribution, YabuildScript.KOTLIN_MODULE, "YABuild Module", "ModuleDsl"));
    }

    private static ScriptDefinition definition(Path root, YabuildScriptDistribution distribution, String filename,
                                               String label, String receiver) {
        var compilation = new ScriptCompilationConfiguration(builder -> {
            builder.put(getDisplayName(builder), label);
            builder.put(getFileExtension(builder), "kts");
            builder.put(getFileNamePattern(builder), Pattern.quote(filename));
            builder.put(getImplicitReceivers(builder), List.of(new KotlinType(DSL_PACKAGE + receiver)));
            // Kotlin groups large script classpaths by the definition's roots when associating sources.
            JvmScriptCompilationKt.updateClasspath(builder, distribution.classes());
            if (!distribution.sources().isEmpty()) {
                var ide = ScriptIdeConfigurationKt.getIde(builder);
                builder.put(ScriptIdeConfigurationKt.getDependenciesSources(ide),
                        List.of(new JvmDependency(distribution.sources())));
            }
            return Unit.INSTANCE;
        });
        return new ScriptDefinition.FromConfigurations(JvmScriptingHostConfigurationKt.getDefaultJvmScriptingHostConfiguration(),
                compilation, new ScriptEvaluationConfiguration(builder -> Unit.INSTANCE)) {
            @Override
            public boolean isScript(SourceCode source) {
                if (!super.isScript(source)) return false;
                if (root == null) return true;
                return source instanceof VirtualFileScriptSource script && script.getVirtualFile().isInLocalFileSystem()
                        && Path.of(script.getVirtualFile().getPath()).toAbsolutePath().normalize().startsWith(root);
            }

            @Override
            public String getDefinitionId() {
                return DSL_PACKAGE + receiver;
            }
        };
    }
}
