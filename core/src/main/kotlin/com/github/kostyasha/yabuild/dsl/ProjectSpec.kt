package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.api.isolation.ClassLoadingPolicy
import com.github.kostyasha.yabuild.utils.TaskPathResolver
import java.util.ArrayList
import org.slf4j.Logger
import org.slf4j.LoggerFactory

open class ProjectSpec : GroovySpec() {
    var isolation: ClassLoadingPolicy? = null

    open val includeModules: MutableList<String> = ArrayList()

    open val serviceEntries: MutableList<ServiceEntry> = ArrayList()

    private var debug: Boolean? = null

    open fun getDebug(): Boolean? {
        return debug
    }

    open fun setDebug(debug: Boolean) {
        this.debug = debug
    }

    open fun includeModule(modulePath: String) {
        log.debug("includeModule(\"{}\")", modulePath)
        // TODO relativise parent
        val child = TaskPathResolver.getChild(modulePath)
        includeModules.add(modulePath)
    }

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
