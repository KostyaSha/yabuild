package com.github.kostyasha.yabuild.api.module;

import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.dsl.ModuleSpec;
import com.github.kostyasha.yabuild.dsl.TasksLineNumberRemember;
import com.github.kostyasha.yabuild.dsl.kts.YabuildDsl;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.tasks.ScriptedTask;
import com.github.kostyasha.yabuild.utils.TaskPathResolver;
import groovy.lang.Binding;
import groovy.lang.GroovyClassLoader;
import groovy.lang.GroovyCodeSource;
import groovy.lang.GroovyShell;
import groovy.util.DelegatingScript;
import org.codehaus.groovy.control.CompilerConfiguration;
import org.codehaus.groovy.control.customizers.ImportCustomizer;
import org.codehaus.groovy.control.customizers.SecureASTCustomizer;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.util.List;

import static com.github.kostyasha.yabuild.api.Project.MODULE_FILE;
import static com.github.kostyasha.yabuild.api.Project.KOTLIN_MODULE_FILE;

//import static com.github.kostyasha.yabuild.api.Project.PREIMPORTED;

/**
 * we can load modules in different ways.
 * For some cases me may want to load only single module.
 * I.e. we call task in single module.
 * TODO variants:
 *  - load only required for task modules
 *  - load everything in parallel
 */
public abstract class ModulesSpecLoader {
    private static final Logger log = LoggerFactory.getLogger(ModulesSpecLoader.class);
    private final Project project;

    protected boolean cacheable = true;

    /**
     * Loader needs to know FS path.
     */
    public ModulesSpecLoader(Project project) {
        this.project = project;
    }

    protected Project getProject() {
        return project;
    }

    public abstract void loadModuleSpecsForTask(String taskPath) throws YABuildException;

    public abstract void loadAllModules(List<String> loadPaths) throws YABuildException;

    public ModuleSpec parseModule(File path, Module module, boolean cacheable, ClassLoader classLoader) throws YABuildException {
        if (path.getName().endsWith(".kts")) {
            return YabuildDsl.runModuleScript(path, module, this);
        }

        DelegatingScript script = null;
        final Binding binding = new Binding();
        module.fillBinding(binding);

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
            if (getProject().isDebug()) {
                cc.setTargetDirectory("target/groovy");
            }
            final ImportCustomizer importCustomizer = new ImportCustomizer();
            importCustomizer.addImports(ScriptedTask.class.getName());
            project.preimportedTasks.forEach(cl -> importCustomizer.addImports(cl.getName()));
            cc.addCompilationCustomizers(importCustomizer);

            final SecureASTCustomizer secureASTCustomizer = new SecureASTCustomizer();
            secureASTCustomizer.addExpressionCheckers(new TasksLineNumberRemember(module.lineMapping));
            cc.addCompilationCustomizers(secureASTCustomizer);

            GroovyShell sh = new GroovyShell(Thread.currentThread().getContextClassLoader(), binding, cc);
            try {
                final GroovyCodeSource codeSource = new GroovyCodeSource(path, "UTF-8");

                script = (DelegatingScript) sh.parse(codeSource);
            } catch (IOException e) {
                throw new YABuildException(e);
            }
        }

        final ModuleSpec moduleSpec = new ModuleSpec(module, this);
        script.setDelegate(moduleSpec);
        script.run();

        log.debug("Parsed Module: {}", moduleSpec);
        return moduleSpec;
    }

    protected Module createAndLoadModule(String modulePath) {
        final Module module = new Module(TaskPathResolver.getChild(modulePath), getProject(), getProject().dir(modulePath));
        module.setPath(modulePath);
        getProject().getModuleRegistry().register(TaskPathResolver.normalizeToAbsolutePath(modulePath), module);

        // Project may contribute plugins into module.
        // Apply ModulePlugin before because it will be used by tasks.
        getProject().pluginsApply(module);

        final File projectFile = getProject().dir(modulePath);
        File loadFile = new File(projectFile, MODULE_FILE);
        if (!loadFile.exists()) {
            loadFile = new File(projectFile, KOTLIN_MODULE_FILE);
        }

        loadToModule(loadFile, module);

        module.applyLocalModifications();
        return module;
    }

    /**
     * Load into Module dsl definition from file.
     */
    public void loadToModule(File loadFile, Module module) {
        final ModuleSpec moduleSpec;
        try {
            moduleSpec = parseModule(loadFile,
                    module,
                    getProject().isCacheable(),
                    Thread.currentThread().getContextClassLoader());
        } catch (Throwable e) {
            throw new YABuildException("Failed to load '" + loadFile.getAbsoluteFile() + "'", e);
        }

        module.fillFromModuleSpec(moduleSpec);

//        for (ModulePluginSpec pluginSpec : moduleSpec.getPlugins().getPluginSpecs()) {
//            Module pluginModule = null;
//            if (pluginSpec.module != null) {
//                pluginModule = loadModule(modulePath + File.separator + pluginSpec.module);
//            }
//            module.addPluginInstance(new ModulePluginInstance(pluginSpec, pluginModule));
//        }
    }
}
