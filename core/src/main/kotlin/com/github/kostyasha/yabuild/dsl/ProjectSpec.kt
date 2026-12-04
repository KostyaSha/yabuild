package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy
import java.util.ArrayList
import org.slf4j.Logger
import org.slf4j.LoggerFactory

open class ProjectSpec : GroovySpec() {
    var isolation: ClassLoadingPolicy? = null

    open val includeModules: MutableList<String> = ArrayList()
    internal val includedProjects = mutableListOf<IncludedProject>()

    open val serviceEntries: MutableList<ServiceEntry> = ArrayList()

    private var debug: Boolean? = null

    open fun getDebug(): Boolean? {
        return debug
    }

    open fun setDebug(debug: Boolean) {
        this.debug = debug
    }

    /** Loads the module at a path relative to the project directory. */
    open fun includeModule(modulePath: String) {
        log.debug("includeModule(\"{}\")", modulePath)
        includeModules.add(modulePath)
    }

    /** Mounts another build at a named path. Its directory is relative to this project or absolute. */
    @JvmOverloads
    fun includeProject(directory: String, name: String = directory.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')) {
        require(name.matches(Regex("[A-Za-z0-9_][A-Za-z0-9_.-]*"))) { "Invalid included project name '$name'" }
        includedProjects.add(IncludedProject(directory, name))
    }

    internal data class IncludedProject(val directory: String, val name: String)

    open fun services(closure: Any) {
        val servicesSpec = ServicesSpec(this)

        GroovySpec.bindClosure<ServicesSpec>(servicesSpec, closure)
    }

    open fun methodMissing(name: String?, arg: Any?) {
        log.debug("test")
    }

    open fun addService(serviceEntry: ServiceEntry) {
        serviceEntries.add(serviceEntry)
    }

    companion object {
        @JvmField
        val log: Logger = LoggerFactory.getLogger(ProjectSpec::class.java)
    }
}
