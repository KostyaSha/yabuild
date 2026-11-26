package com.github.kostyasha.yabuild.dsl;

import groovy.lang.Binding;
import groovy.lang.GroovyCodeSource;
import groovy.lang.GroovyShell;
import groovy.util.DelegatingScript;
import org.codehaus.groovy.control.CompilerConfiguration;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps project and module script bytecode available for implementation tracking. */
public final class GroovyScripts {
    private GroovyScripts() {}

    public static DelegatingScript parseScript(ScriptBytecode scripts, ClassLoader parent, Binding binding, CompilerConfiguration config,
                                        GroovyCodeSource source) {
        Map<String, byte[]> compiled = new HashMap<>();
        config.setBytecodePostprocessor((name, bytes) -> {
            compiled.put(name, bytes);
            return bytes;
        });
        DelegatingScript script = (DelegatingScript) new GroovyShell(parent, binding, config).parse(source);
        scripts.record(script.getClass().getClassLoader(), compiled);
        return script;
    }
}
