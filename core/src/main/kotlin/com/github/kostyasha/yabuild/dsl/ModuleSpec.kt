package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.api.module.ModulesSpecLoader
import java.io.File
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * Only DSL info.
 * Doesn't know about path and other things that will be in ModuleDescriptor.
 */
open class ModuleSpec(private val module: Module, private val modulesSpecLoader: ModulesSpecLoader) : GroovySpec() {
    var isolation: ClassLoadingPolicy?
        get() = module.isolation
        set(value) { module.isolation = value }


    /**
     * Returns 'tasks' object where you can register new task or reference existing.
     */
    //    public TasksSpec getTasks()
    //    {
    //        return tasks;
    //    }
    open var description: String? = null

    open val plugins = ModulePluginsSpec(module)

    private val sourceScopes = SourceScopesSpec(module)

    fun sourceScopes(action: Any) {
        ScriptActions.configure(action, sourceScopes, module)
    }

    @JvmName("configureSourceScopes")
    fun sourceScopes(configure: SourceScopesSpec.() -> Unit) {
        sourceScopes.configure()
    }

    /** Resolves a file relative to this module's directory. */
    open fun file(path: String): File = module.file(path)

    open fun include(path: String) {
        val file = file(path)
        log.info("Including: " + file.getAbsolutePath())
        modulesSpecLoader.loadToModule(file, module)
    }

    override fun toString(): String {
        val sb = StringBuilder("ModuleSpec{")
        sb.append("description='").append(description).append('\'')
        //        sb.append(", tasks=").append(tasks);
        sb.append(", plugins=").append(plugins)
        sb.append('}')
        return sb.toString()
    }

    companion object {
        private val log: Logger = LoggerFactory.getLogger(ModuleSpec::class.java)
    }
}
