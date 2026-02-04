package com.github.kostyasha.yabuild.dsl;

import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.api.module.ModulesSpecLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;

/**
 * Only DSL info.
 * Doesn't know about path and other things that will be in ModuleDescriptor.
 */
public class ModuleSpec extends GroovySpec {
    private static Logger log = LoggerFactory.getLogger(ModuleSpec.class);
    private final Module module;

    private String description;

    private ModulePluginsSpec plugins;
    private final ModulesSpecLoader modulesSpecLoader;

    public ModuleSpec(Module module, ModulesSpecLoader modulesSpecLoader) {
        this.module = module;
        plugins = new ModulePluginsSpec(module);
        this.modulesSpecLoader = modulesSpecLoader;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    /**
     * Returns 'tasks' object where you can register new task or reference existing.
     */
//    public TasksSpec getTasks()
//    {
//        return tasks;
//    }

    public String getDescription() {
        return description;
    }

    public ModulePluginsSpec getPlugins() {
        return plugins;
    }

    public void include(String path) {
        File file = module.file(path);
        log.info("Including: " + file.getAbsolutePath());
        modulesSpecLoader.loadToModule(file, module);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder("ModuleSpec{");
        sb.append("description='").append(description).append('\'');
//        sb.append(", tasks=").append(tasks);
        sb.append(", plugins=").append(plugins);
        sb.append('}');
        return sb.toString();
    }
}
