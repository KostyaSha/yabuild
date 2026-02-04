package com.github.kostyasha.yabuild.api.module;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.util.List;

public class ParallelAllModulesSpecLoader extends ModulesSpecLoader {

    public ParallelAllModulesSpecLoader(Project project) {
        super(project);
    }

    @Override
    public void loadModuleSpecsForTask(String taskPath) throws YABuildException {
        createAndLoadModule(taskPath);
    }


    @Override
    public void loadAllModules(List<String> loadPaths) throws YABuildException {
        loadPaths.parallelStream().forEach(this::createAndLoadModule);
    }

}
