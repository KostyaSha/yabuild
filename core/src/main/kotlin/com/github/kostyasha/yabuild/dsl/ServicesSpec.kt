package com.github.kostyasha.yabuild.dsl

import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin
import org.slf4j.Logger
import org.slf4j.LoggerFactory

open class ServicesSpec(projectSpec: ProjectSpec) : GroovySpec() {
    private val projectSpec: ProjectSpec

    init {
        this.projectSpec = projectSpec
    }

    //    public void methodMissing(String name, Object arg) {
    //        log.debug("test");
    //    }
    open fun apply(clazz: Class<out ProjectPlugin>?): ServiceEntry {
        val serviceEntry = ServiceEntry()
        projectSpec.addService(serviceEntry)
        serviceEntry.setClass(clazz)
        return serviceEntry
    }

    companion object {
        @JvmField
        val log: Logger? = LoggerFactory.getLogger(ServicesSpec::class.java)
    }
}
