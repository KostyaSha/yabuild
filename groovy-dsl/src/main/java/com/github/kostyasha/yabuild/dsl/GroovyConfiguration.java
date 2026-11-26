package com.github.kostyasha.yabuild.dsl;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.api.module.ModulesSpecLoader;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.tasks.ScriptedTask;
import groovy.lang.*;
import groovy.util.DelegatingScript;
import org.codehaus.groovy.control.CompilerConfiguration;
import org.codehaus.groovy.control.customizers.ImportCustomizer;
import org.codehaus.groovy.control.customizers.SecureASTCustomizer;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.File;
import java.io.IOException;

public final class GroovyConfiguration implements ConfigurationLanguage {
    private static final Logger log = LoggerFactory.getLogger(GroovyConfiguration.class);
    @Override public String getSuffix() { return "groovy"; }

    @Override
    public ProjectSpec project(File projectPath, Project project, boolean cacheable) {
        DelegatingScript script = null;
        if (cacheable) {
            try {
                final GroovyClassLoader groovyClassLoader = new GroovyClassLoader(project.getClass().getClassLoader());
                groovyClassLoader.addClasspath("target/groovy");
                final String modClass = ("mobile_fw.project.yabuild_project")
                        .replace("/", ".")
                        .replace("-", "_");
                final Class<?> aClass = groovyClassLoader.loadClass(modClass);

                if (aClass != null) {
                    script = (DelegatingScript) InvokerHelper.createScript(aClass, new Binding());
                }
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        }

        if (script == null) {
            final CompilerConfiguration cc = new CompilerConfiguration();
            cc.setScriptBaseClass(DelegatingScript.class.getName());
            if (project.isDebug()) {
                cc.setTargetDirectory("target/groovy");
            }

            final ImportCustomizer importCustomizer = new ImportCustomizer();
            project.preimportedTasks.forEach(cl -> importCustomizer.addImports(cl.getName()));
            cc.addCompilationCustomizers(importCustomizer);

            try {
                script = GroovyScripts.parseScript(project.getScriptBytecode(), project.getClass().getClassLoader(), new Binding(), cc,
                        new GroovyCodeSource(projectPath, cc.getSourceEncoding()));
            } catch (IOException e) {
                throw new YABuildException(e);
            }
        }

        final ProjectSpec projectSpec = new ProjectSpec();
        script.setDelegate(projectSpec);
        script.run();

        log.debug("Processed projectSpec: {}", projectSpec);
        return projectSpec;
    }

    @Override
    public ModuleSpec module(File path, Module module, ModulesSpecLoader loader, boolean cacheable, ClassLoader classLoader) {
        Project project = module.getProject();
        DelegatingScript script = null;
        final Binding binding = new Binding();
        module.getPlugins().forEach(plugin -> {
            if (plugin.getDSL() != null) binding.setVariable(plugin.getBindAs(), plugin.getDSL());
        });

        // TODO when loading the same file from include, pick already compiled,
        //  but initial compilation may happen in one of parallel threads.
        //  Probably extract compilation into some manager.
        if (cacheable) {
            try (GroovyClassLoader groovyClassLoader = new GroovyClassLoader(classLoader)) {
                groovyClassLoader.addClasspath("target/groovy");
                final String modClass = ("mobile_fw" + module.getPath().replace("//", "/") + ".yabuild_module").replace("/", ".").replace("-", "_");
                final Class<?> aClass = groovyClassLoader.loadClass(modClass);

                if (aClass != null) {
                    script = (DelegatingScript) InvokerHelper.createScript(aClass, binding);
                }
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        }

        if (script == null) {
            final CompilerConfiguration cc = new CompilerConfiguration();
            cc.setScriptBaseClass(DelegatingScript.class.getName());
            if (project.isDebug()) {
                cc.setTargetDirectory("target/groovy");
            }
            final ImportCustomizer importCustomizer = new ImportCustomizer();
            importCustomizer.addImports(ScriptedTask.class.getName());
            project.preimportedTasks.forEach(cl -> importCustomizer.addImports(cl.getName()));
            cc.addCompilationCustomizers(importCustomizer);

            final SecureASTCustomizer secureASTCustomizer = new SecureASTCustomizer();
            secureASTCustomizer.addExpressionCheckers(new TasksLineNumberRemember(module.lineMapping));
            cc.addCompilationCustomizers(secureASTCustomizer);

            try {
                final GroovyCodeSource codeSource = new GroovyCodeSource(path, "UTF-8");

                script = GroovyScripts.parseScript(project.getScriptBytecode(), classLoader, binding, cc, codeSource);
            } catch (IOException e) {
                throw new YABuildException(e);
            }
        }

        final ModuleSpec moduleSpec = new ModuleSpec(module, loader);
        script.setDelegate(moduleSpec);
        script.run();

        log.debug("Parsed Module: {}", moduleSpec);
        return moduleSpec;
    }

}
