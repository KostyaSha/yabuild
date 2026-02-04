package com.github.kostyasha.yabuild.plugins.groovy_config;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin;

public class GroovyConfigProjectPlugin extends ProjectPlugin {

    public GroovyConfigProjectPlugin(Project project) {
        super(project);
    }

    @Override
    public void apply(Module module) {
        GroovyConfigModulePluginInstance pluginInstance = new GroovyConfigModulePluginInstance(getName(), module);
        module.addPluginInstance(pluginInstance);
    }
}
