package com.github.kostyasha.yabuild.dsl;

import com.github.kostyasha.yabuild.api.module.Module;
import groovy.lang.Closure;

public final class GroovyActionProvider implements ScriptActionProvider {
    @Override public Class<?> getActionType() { return Closure.class; }

    @Override
    public Object invoke(Object action, Object receiver, Module module, Object[] arguments) {
        Closure<?> closure = (Closure<?>) action;
        if (module != null) {
            module.getPlugins().forEach(plugin -> {
                if (plugin.getBindAs() != null && plugin.getDSL() != null) {
                    closure.setProperty(plugin.getBindAs(), plugin.getDSL());
                }
            });
        }
        closure.setDelegate(receiver);
        closure.setResolveStrategy(Closure.DELEGATE_FIRST);
        return closure.call(arguments);
    }
}
