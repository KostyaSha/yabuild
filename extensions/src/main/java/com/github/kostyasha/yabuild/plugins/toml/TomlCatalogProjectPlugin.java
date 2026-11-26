package com.github.kostyasha.yabuild.plugins.toml;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.dsl.DependencyCatalog;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin;
import com.github.kostyasha.yabuild.plugins.module.ModulePluginInstance;
import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin;

public final class TomlCatalogProjectPlugin extends ProjectPlugin {
    private final DependencyCatalog catalog;

    public TomlCatalogProjectPlugin(Project project) {
        super(project);
        var file = project.file("libs.versions.toml");
        if (!file.exists() && project.file("gradle/libs.versions.toml").isFile()) {
            file = project.file("gradle/libs.versions.toml");
        }
        catalog = TomlDependencyCatalog.read(file.toPath());
    }

    @Override
    public void apply(Module module) {
        String alias = getName() == null ? "libs" : getName();
        if (module.findModulePlugin(alias) != null) {
            throw new YABuildException("Plugin name '" + alias + "' is already bound in " + module.getPath());
        }
        var plugin = new ModulePlugin(alias, module) {
            @Override
            public DependencyCatalog getDSL() {
                return catalog;
            }
        };
        module.addPluginInstance(new ModulePluginInstance(alias, module) {
            @Override
            public ModulePlugin getModulePlugin() {
                return plugin;
            }
        });
    }
}
