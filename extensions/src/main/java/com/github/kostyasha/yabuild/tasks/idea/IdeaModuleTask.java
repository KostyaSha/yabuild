package com.github.kostyasha.yabuild.tasks.idea;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.StringsProvider;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.api.module.SourceScopeKind;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import java.util.List;
import java.util.Map;
import java.util.EnumMap;
import java.util.LinkedHashSet;

import static com.github.kostyasha.yabuild.tasks.idea.IdeaModuleSource.Type.EXCLUDE;
import static com.github.kostyasha.yabuild.tasks.idea.IdeaModuleSource.Type.RESOURCES;
import static com.github.kostyasha.yabuild.tasks.idea.IdeaModuleSource.Type.SOURCES;
import static com.github.kostyasha.yabuild.tasks.idea.IdeaModuleSource.Type.TESTS;
import static com.github.kostyasha.yabuild.tasks.idea.IdeaModuleSource.Type.TEST_RESOURCES;


@Task(IdeaModuleTaskSpec.class)
public class IdeaModuleTask extends AbstractTask {

    @Input(required = false)
    String sourceLevel;

//    @Input(required = false)
//    StringsProvider modules;

    @Input(required = false)
    StringsProvider sources;

    @Input(required = false)
    StringsProvider resources;

    @Input(required = false)
    StringsProvider testSources;

    @Input(required = false)
    StringsProvider testResources;

    @Input(required = false)
    StringsProvider exclude;

//    @Input
//    @Optional
//    ProductsProvider testLibs;
//
//    @Input
//    @Optional
//    ProductsProvider libs;

    @Input
    IdeaDependenciesProvider deps;

    @Input(required = false)
    Map<IdeaModuleSource.Type, List<String>> sourceLayout;

    @Output
    IdeaModule ideaModule;

    @Override
    public void setModule(Module module) {
        super.setModule(module);
        var roots = new EnumMap<IdeaModuleSource.Type, LinkedHashSet<String>>(IdeaModuleSource.Type.class);
        for (var scope : module.getSourceScopes().values()) {
            boolean test = scope.getKind() == SourceScopeKind.TEST;
            roots.computeIfAbsent(test ? TESTS : SOURCES, ignored -> new LinkedHashSet<>()).addAll(scope.getSources());
            roots.computeIfAbsent(test ? TEST_RESOURCES : RESOURCES, ignored -> new LinkedHashSet<>()).addAll(scope.getResources());
        }
        sourceLayout = new EnumMap<>(IdeaModuleSource.Type.class);
        roots.forEach((type, paths) -> {
            if (!paths.isEmpty()) sourceLayout.put(type, List.copyOf(paths));
        });
    }

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        logln("Running Idea module task");
        ideaModule = new IdeaModule();

        ideaModule.setName(getModule().getName());
        sourceLayout.forEach((type, paths) -> ideaModule.getSources().add(new IdeaModuleSource(paths, type)));
        if (sources != null) {
            final IdeaModuleSource moduleSource = new IdeaModuleSource(sources.get(), SOURCES);
            ideaModule.getSources().add(moduleSource);
        }
        if (resources != null) {
            final IdeaModuleSource moduleSource = new IdeaModuleSource(resources.get(), RESOURCES);
            ideaModule.getSources().add(moduleSource);
        }
        if (testSources != null) {
            final IdeaModuleSource moduleSource = new IdeaModuleSource(testSources.get(), TESTS);
            ideaModule.getSources().add(moduleSource);
        }
        if (testResources != null) {
            final IdeaModuleSource moduleSource = new IdeaModuleSource(testResources.get(), TEST_RESOURCES);
            ideaModule.getSources().add(moduleSource);
        }
        if (exclude != null) {
            final IdeaModuleSource moduleSource = new IdeaModuleSource(exclude.get(), EXCLUDE);
            ideaModule.getSources().add(moduleSource);
        }
        if (sourceLevel != null) {
            ideaModule.setSourceLevel(sourceLevel);
        }

        ideaModule.getDeps().addAll(deps.get());
     }

}
