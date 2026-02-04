package com.github.kostyasha.yabuild.dsl;

import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin;

/**
 * Info about service that we want to contribute.
 * If it has name, then name is exposed as variable into project.
 */
public class ServiceEntry {
    private Class<ProjectPlugin> clazz;
    private String named;

    public void setClass(Class<ProjectPlugin> clazz) {
        this.clazz = clazz;
    }

    public Class<ProjectPlugin> getClazz() {
        return clazz;
    }

    public void setNamed(String named) {
        this.named = named;
    }

    public void named(String named) {
        this.named = named;
    }

    public String getNamed() {
        return named;
    }

//    public void methodMissing(String name, Object arg) {
////        log.debug("test");
//    }
}
